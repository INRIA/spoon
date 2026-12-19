/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

import spoon.metamodel.Metamodel;
import spoon.metamodel.MetamodelProperty;
import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtAbstractInvocation;
import spoon.reflect.code.CtConditional;
import spoon.reflect.code.CtConstructorCall;
import spoon.reflect.code.CtExecutableReferenceExpression;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtIf;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLambda;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtFieldRead;
import spoon.reflect.code.CtNewArray;
import spoon.reflect.code.CtTypeAccess;
import spoon.reflect.code.CtVariableAccess;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.visitor.filter.TypeFilter;
import spoon.reflect.meta.ContainerKind;
import spoon.reflect.path.CtRole;
import spoon.reflect.reference.CtArrayTypeReference;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.reference.CtIntersectionTypeReference;
import spoon.reflect.reference.CtTypeParameterReference;
import spoon.reflect.reference.CtWildcardReference;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.reference.CtVariableReference;

final class ElementMatcher {
	private final PatternIndex index;
	private final Map<String, List<Predicate<? super CtExpression<?>>>> conditions;
	private final boolean strict;
	private final Map<CtElement, List<MetamodelProperty>> propertyOrder = new IdentityHashMap<>();

	ElementMatcher(PatternIndex index, Map<String, List<Predicate<? super CtExpression<?>>>> conditions) {
		this(index, conditions, false);
	}

	private ElementMatcher(PatternIndex index, Map<String, List<Predicate<? super CtExpression<?>>>> conditions, boolean strict) {
		this.index = index;
		this.conditions = conditions;
		this.strict = strict;
	}

	private static final ElementMatcher EQUALITY = new ElementMatcher(PatternIndex.EMPTY, Collections.emptyMap(), true);

	static boolean sameCode(CtElement a, CtElement b) {
		return a == b || EQUALITY.match(a, b, Bindings.empty()) != null;
	}

	private static boolean sameCode(List<? extends CtElement> a, List<? extends CtElement> b) {
		if (a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			if (!sameCode(a.get(i), b.get(i))) {
				return false;
			}
		}
		return true;
	}

	static boolean isAnyOf(Object element) {
		return TemplateCalls.is(element, "anyOf");
	}

	private boolean satisfies(Hole hole, CtExpression<?> value) {
		for (Predicate<? super CtExpression<?>> condition : conditions.getOrDefault(hole.getName(), List.of())) {
			if (!condition.test(value)) {
				return false;
			}
		}
		return true;
	}

	Bindings match(Object pattern, Object target, Bindings bindings) {
		if (isAnyOf(pattern)) {
			for (CtExpression<?> alternative : ((CtInvocation<?>) pattern).getArguments()) {
				Bindings result = match(alternative, target, bindings);
				if (result != null) {
					return result;
				}
			}
			return null;
		}
		if (pattern instanceof CtInvocation && index.placeholderCalls().containsKey(pattern)) {
			return matchPlaceholder((CtInvocation<?>) pattern, target, bindings);
		}
		if (TemplateCalls.is(pattern, "isInstance")) {
			return matchIsInstance((CtInvocation<?>) pattern, target, bindings);
		}
		if (TemplateCalls.is(pattern, "clazz")) {
			return matchClassLiteral((CtInvocation<?>) pattern, target, bindings);
		}
		if (pattern instanceof CtElement) {
			Hole hole = index.occurrences().get(pattern);
			if (hole != null) {
				return bind(hole, (CtExpression<?>) pattern, target, bindings);
			}
			if (!(target instanceof CtElement)) {
				return null;
			}
			return matchElement((CtElement) pattern, (CtElement) target, bindings);
		}
		return Objects.equals(pattern, target) ? bindings : null;
	}

	private Bindings bind(Hole hole, CtExpression<?> occurrence, Object target, Bindings bindings) {
		if (!(target instanceof CtExpression)) {
			return null;
		}
		CtExpression<?> value = (CtExpression<?>) target;
		Bindings current = bindings;
		List<CtTypeReference<?>> casts = occurrence.getTypeCasts();
		if (!casts.isEmpty()) {
			current = matchCasts(casts, value.getTypeCasts(), bindings);
			if (current == null) {
				return null;
			}
			value = withoutCasts(value);
		}
		Bindings result = acceptValue(hole, hole.getType(), value, current);
		return result == null ? null : bindConsistently(result, hole.getName(), List.of(value), false);
	}

	private Bindings acceptValue(Hole hole, CtTypeReference<?> type, Object target, Bindings bindings) {
		if (!(target instanceof CtElement) || !Expressions.isValue((CtElement) target)) {
			return null;
		}
		CtExpression<?> value = (CtExpression<?>) target;
		if (usesBoundLocal(value, Set.of(), bindings) || !satisfies(hole, value)) {
			return null;
		}
		return index.unifier().accept(type, Expressions.staticType(value), bindings);
	}

	private static Bindings bindConsistently(Bindings bindings, String name, List<? extends CtElement> values, boolean repeated) {
		if (bindings.contains(name)) {
			return sameCode(bindings.getAll(name), values) ? bindings : null;
		}
		return repeated ? bindings.withAll(name, values) : bindings.with(name, values.get(0));
	}

	private static CtExpression<?> withoutCasts(CtExpression<?> expression) {
		CtExpression<?> copy = expression.clone();
		copy.setTypeCasts(new ArrayList<>());
		copy.setParent(expression.getParent());
		return copy;
	}

	private Bindings matchCasts(List<CtTypeReference<?>> pattern, List<CtTypeReference<?>> target, Bindings bindings) {
		if (pattern.size() != target.size()) {
			return null;
		}
		Bindings result = bindings;
		for (int i = 0; i < pattern.size() && result != null; i++) {
			result = index.unifier().unifyArgument(pattern.get(i), target.get(i), result);
			if (result != null && index.unifier().isTypeVariable(pattern.get(i))
					&& !sameType(result.getType(pattern.get(i).getSimpleName()).orElse(null), target.get(i))) {
				return null;
			}
		}
		return result;
	}

	private static boolean sameType(CtTypeReference<?> a, CtTypeReference<?> b) {
		if (a == null || b == null || !TypeUnifier.sameErasure(a, b)) {
			return false;
		}
		List<CtTypeReference<?>> aArguments = explicitArguments(a);
		List<CtTypeReference<?>> bArguments = explicitArguments(b);
		if (aArguments.size() != bArguments.size()) {
			return false;
		}
		for (int i = 0; i < aArguments.size(); i++) {
			CtTypeReference<?> x = aArguments.get(i);
			CtTypeReference<?> y = bArguments.get(i);
			if (x instanceof CtWildcardReference || y instanceof CtWildcardReference ? !x.toString().equals(y.toString()) : !sameType(x, y)) {
				return false;
			}
		}
		return true;
	}

	private static List<CtTypeReference<?>> explicitArguments(CtTypeReference<?> type) {
		List<CtTypeReference<?>> result = new ArrayList<>();
		for (CtTypeReference<?> argument : type.getActualTypeArguments()) {
			if (!argument.isImplicit()) {
				result.add(argument);
			}
		}
		return result;
	}

	private Bindings bindRepeated(Hole hole, List<Object> targets, Bindings bindings) {
		if (hole.isVarargs() && targets.size() == 1) {
			Bindings asArray = bindVarargsArray(hole, targets.get(0), bindings);
			if (asArray != null) {
				return bindConsistently(asArray, hole.getName(), List.of((CtElement) targets.get(0)), true);
			}
		}
		CtTypeReference<?> itemType = hole.getType();
		if (hole.isVarargs() && itemType instanceof CtArrayTypeReference) {
			itemType = ((CtArrayTypeReference<?>) itemType).getComponentType();
		}
		Bindings result = bindings;
		List<CtElement> values = new ArrayList<>(targets.size());
		for (Object target : targets) {
			result = acceptValue(hole, itemType, target, result);
			if (result == null) {
				return null;
			}
			values.add((CtElement) target);
		}
		return bindConsistently(result, hole.getName(), values, true);
	}

	private Bindings bindVarargsArray(Hole hole, Object target, Bindings bindings) {
		if (!(target instanceof CtElement) || !Expressions.isValue((CtElement) target)) {
			return null;
		}
		CtExpression<?> single = (CtExpression<?>) target;
		CtTypeReference<?> singleType = Expressions.staticType(single);
		if (!(singleType instanceof CtArrayTypeReference) || !satisfies(hole, single)) {
			return null;
		}
		CtTypeReference<?> actual = hole.getType() instanceof CtArrayTypeReference ? singleType : ((CtArrayTypeReference<?>) singleType).getComponentType();
		return index.unifier().accept(hole.getType(), actual, bindings);
	}

	private boolean isStatementPlaceholder(Object element) {
		if (!(element instanceof CtInvocation) || !index.placeholderCalls().containsKey(element)) {
			return false;
		}
		CtInvocation<?> call = (CtInvocation<?>) element;
		return index.placeholderCalls().get(call).isVoid() && call.isParentInitialized() && call.getRoleInParent() == CtRole.STATEMENT;
	}

	private Bindings matchStatements(CtInvocation<?> call, List<?> targets, Bindings bindings) {
		List<CtElement> statements = new ArrayList<>(targets.size());
		for (Object target : targets) {
			if (!(target instanceof CtStatement) || ((CtElement) target).isImplicit()) {
				return null;
			}
			statements.add((CtElement) target);
		}
		PlaceholderMethod placeholder = index.placeholderCalls().get(call);
		List<List<CtElement>> arguments = placeholderArguments(call, placeholder, statements, null, bindings);
		return arguments == null ? null : bindPlaceholder(bindings, placeholder.getName(), Bindings.PlaceholderValue.ofStatements(statements, arguments));
	}

	private Bindings matchPlaceholder(CtInvocation<?> call, Object target, Bindings bindings) {
		if (isStatementPlaceholder(call)) {
			return target instanceof CtStatement ? matchStatements(call, List.of(target), bindings) : null;
		}
		if (!(target instanceof CtExpression) || !Expressions.isValue((CtElement) target)) {
			return null;
		}
		CtExpression<?> expression = (CtExpression<?>) target;
		PlaceholderMethod placeholder = index.placeholderCalls().get(call);
		List<List<CtElement>> arguments = placeholderArguments(call, placeholder, List.of(expression), expression, bindings);
		if (arguments == null) {
			return null;
		}
		Bindings result = placeholder.isVoid() ? bindings : index.unifier().accept(placeholder.getReturnType(), Expressions.staticType(expression), bindings);
		return result == null ? null : bindPlaceholder(result, placeholder.getName(), Bindings.PlaceholderValue.ofExpression(expression, arguments));
	}

	private List<List<CtElement>> placeholderArguments(CtInvocation<?> call, PlaceholderMethod placeholder, List<CtElement> scopes,
			CtExpression<?> identity, Bindings bindings) {
		List<List<CtElement>> arguments = new ArrayList<>();
		Set<CtElement> covered = Collections.newSetFromMap(new IdentityHashMap<>());
		for (int i = 0; i < call.getArguments().size(); i++) {
			List<CtElement> uses = new ArrayList<>();
			for (CtElement scope : scopes) {
				List<CtElement> found = findUses(call.getArguments().get(i), scope, bindings);
				if (found == null) {
					return null;
				}
				uses.addAll(found);
			}
			if (uses.isEmpty() && !placeholder.isOptional(i)) {
				return null;
			}
			if (identity != null && !placeholder.allowsIdentity() && uses.size() == 1 && uses.get(0) == identity) {
				return null;
			}
			for (CtElement use : uses) {
				covered.addAll(use.getElements(new TypeFilter<>(CtElement.class)));
			}
			arguments.add(uses);
		}
		for (CtElement scope : scopes) {
			if (usesBoundLocal(scope, covered, bindings)) {
				return null;
			}
		}
		return arguments;
	}

	private static Bindings bindPlaceholder(Bindings bindings, String name, Bindings.PlaceholderValue value) {
		Bindings.PlaceholderValue previous = bindings.getPlaceholder(name);
		if (previous == null) {
			return bindings.withPlaceholder(name, value);
		}
		return previous.isStatements() == value.isStatements() && sameCode(previous.elements(), value.elements()) ? bindings : null;
	}

	private static boolean usesBoundLocal(CtElement element, Set<CtElement> covered, Bindings bindings) {
		if (bindings.getLocalTargets().isEmpty()) {
			return false;
		}
		for (CtVariableAccess<?> access : element.getElements(new TypeFilter<>(CtVariableAccess.class))) {
			if (!covered.contains(access) && access.getVariable() != null && bindings.isLocalTarget(access.getVariable().getDeclaration())) {
				return true;
			}
		}
		return false;
	}

	private List<CtElement> findUses(CtExpression<?> argument, CtElement expression, Bindings bindings) {
		if (argument instanceof CtVariableAccess) {
			CtVariable<?> local = index.localReferences().get(((CtVariableAccess<?>) argument).getVariable());
			if (local != null) {
				CtVariable<?> target = bindings.getLocal(local);
				return target == null ? null : PlaceholderUses.find(expression, target);
			}
		}
		Hole hole = index.occurrences().get(argument);
		if (hole != null) {
			if (!bindings.contains(hole.getName())) {
				return null;
			}
			List<CtTypeReference<?>> casts = argument.getTypeCasts();
			if (casts.isEmpty()) {
				return PlaceholderUses.find(expression, bindings.get(hole.getName()));
			}
			List<CtElement> uses = new ArrayList<>();
			for (CtElement use : PlaceholderUses.find(expression, bindings.get(hole.getName()), true)) {
				if (matchCasts(casts, ((CtExpression<?>) use).getTypeCasts(), bindings) != null) {
					uses.add(use);
				}
			}
			return uses;
		}
		List<CtElement> uses = new ArrayList<>();
		collectMatching(argument, expression, bindings, uses);
		return uses;
	}

	private void collectMatching(CtExpression<?> argument, CtElement element, Bindings bindings, List<CtElement> uses) {
		if (element instanceof CtExpression && match(argument, element, bindings) != null) {
			uses.add(element);
			return;
		}
		for (CtElement child : element.getDirectChildren()) {
			collectMatching(argument, child, bindings, uses);
		}
	}

	private Bindings matchIsInstance(CtInvocation<?> pattern, Object target, Bindings bindings) {
		if (!(target instanceof CtBinaryOperator) || ((CtBinaryOperator<?>) target).getKind() != BinaryOperatorKind.INSTANCEOF
				|| pattern.getActualTypeArguments().size() != 1 || pattern.getArguments().size() != 1) {
			return null;
		}
		CtBinaryOperator<?> instanceOf = (CtBinaryOperator<?>) target;
		Bindings result = match(pattern.getArguments().get(0), instanceOf.getLeftHandOperand(), bindings);
		if (result == null || !(instanceOf.getRightHandOperand() instanceof CtTypeAccess)) {
			return null;
		}
		return matchElement(pattern.getActualTypeArguments().get(0), ((CtTypeAccess<?>) instanceOf.getRightHandOperand()).getAccessedType(), result);
	}

	private Bindings matchClassLiteral(CtInvocation<?> pattern, Object target, Bindings bindings) {
		if (!(target instanceof CtFieldRead) || pattern.getActualTypeArguments().size() != 1) {
			return null;
		}
		CtFieldRead<?> literal = (CtFieldRead<?>) target;
		if (!"class".equals(literal.getVariable().getSimpleName()) || !(literal.getTarget() instanceof CtTypeAccess)) {
			return null;
		}
		return matchElement(pattern.getActualTypeArguments().get(0), ((CtTypeAccess<?>) literal.getTarget()).getAccessedType(), bindings);
	}

	private Bindings matchElement(CtElement pattern, CtElement target, Bindings bindings) {
		if (pattern instanceof CtTypeReference && index.unifier().isTypeVariable((CtTypeReference<?>) pattern)) {
			return target instanceof CtTypeReference ? index.unifier().unifyArgument((CtTypeReference<?>) pattern, (CtTypeReference<?>) target, bindings) : null;
		}
		if (pattern.getClass() != target.getClass()) {
			return null;
		}
		if (pattern instanceof CtTypeReference && !(pattern instanceof CtTypeParameterReference) && !(pattern instanceof CtArrayTypeReference)
				&& !(pattern instanceof CtIntersectionTypeReference)) {
			return matchTypeReference((CtTypeReference<?>) pattern, (CtTypeReference<?>) target, bindings);
		}
		if (pattern instanceof CtExecutableReference) {
			return matchesCall((CtExecutableReference<?>) pattern, (CtExecutableReference<?>) target, null) ? bindings : null;
		}
		if (pattern instanceof CtInvocation && !matchesCall(((CtInvocation<?>) pattern).getExecutable(), ((CtInvocation<?>) target).getExecutable(), ((CtInvocation<?>) target).getTarget())) {
			return null;
		}
		if (pattern instanceof CtExecutableReferenceExpression) {
			CtExecutableReferenceExpression<?, ?> reference = (CtExecutableReferenceExpression<?, ?>) target;
			if (!matchesCall(((CtExecutableReferenceExpression<?, ?>) pattern).getExecutable(), reference.getExecutable(), reference.getTarget())) {
				return null;
			}
		}
		CtVariable<?> referencedLocal = index.localReferences().get(pattern);
		if (referencedLocal != null) {
			return matchLocal(referencedLocal, ((CtVariableReference<?>) target).getDeclaration(), bindings);
		}
		boolean declaresLocal = pattern instanceof CtVariable && index.localDeclarations().contains(pattern);
		boolean numericLiterals = !strict && pattern instanceof CtLiteral && isNumericLiteral((CtLiteral<?>) pattern) && isNumericLiteral((CtLiteral<?>) target);
		if (numericLiterals && !sameConvertedNumber((CtLiteral<?>) pattern, (CtLiteral<?>) target)) {
			return null;
		}
		Bindings result = bindings;
		for (MetamodelProperty property : orderedProperties(pattern)) {
			CtRole role = property.getRole();
			if (property.isDerived() || isIgnored(role, pattern) || declaresLocal && role == CtRole.NAME || numericLiterals && role == CtRole.VALUE) {
				continue;
			}
			result = matchValue(property.getContainerKind(), property.getValue(pattern), property.getValue(target), result);
			if (result == null) {
				return index.swappedBranches() ? matchNegatedBranches(pattern, target, bindings) : null;
			}
		}
		return declaresLocal ? matchLocal((CtVariable<?>) pattern, (CtVariable<?>) target, result) : result;
	}

	private static final Set<CtRole> DECLARING_ROLES = Set.of(CtRole.PARAMETER, CtRole.FOREACH_VARIABLE, CtRole.FOR_INIT, CtRole.VARIABLE);

	private List<MetamodelProperty> orderedProperties(CtElement element) {
		if (strict) {
			return sortedProperties(element);
		}
		return propertyOrder.computeIfAbsent(element, this::sortedProperties);
	}

	private List<MetamodelProperty> sortedProperties(CtElement element) {
		List<MetamodelProperty> properties = new ArrayList<>(Metamodel.getInstance().getConcept(element.getClass()).getProperties());
		properties.sort((a, b) -> Integer.compare(rank(a, element), rank(b, element)));
		return properties;
	}

	private int rank(MetamodelProperty property, CtElement element) {
		if (DECLARING_ROLES.contains(property.getRole())) {
			return 0;
		}
		if (index.placeholderCalls().isEmpty() || property.isDerived()) {
			return 1;
		}
		Object value = property.getValue(element);
		Collection<?> values = value instanceof Collection ? (Collection<?>) value : value instanceof Map ? ((Map<?, ?>) value).values() : Collections.singletonList(value);
		for (Object item : values) {
			if (item instanceof CtElement && containsPlaceholder((CtElement) item)) {
				return 2;
			}
		}
		return 1;
	}

	private boolean containsPlaceholder(CtElement element) {
		return index.placeholderAncestors().contains(element);
	}

	private Bindings matchNegatedBranches(CtElement pattern, CtElement target, Bindings bindings) {
		if (pattern instanceof CtConditional && target instanceof CtConditional) {
			CtConditional<?> p = (CtConditional<?>) pattern;
			CtConditional<?> t = (CtConditional<?>) target;
			if (!p.getTypeCasts().isEmpty() || !t.getTypeCasts().isEmpty()) {
				return null;
			}
			Bindings result = match(p.getThenExpression(), t.getElseExpression(), bindings);
			result = result == null ? null : match(p.getElseExpression(), t.getThenExpression(), result);
			return result == null ? null : match(p.getCondition(), negatedCopy(t.getCondition()), result);
		}
		if (pattern instanceof CtIf && target instanceof CtIf) {
			CtIf p = (CtIf) pattern;
			CtIf t = (CtIf) target;
			if (p.getElseStatement() == null || t.getElseStatement() == null) {
				return null;
			}
			Bindings result = match(p.getThenStatement(), t.getElseStatement(), bindings);
			result = result == null ? null : match(p.getElseStatement(), t.getThenStatement(), result);
			return result == null ? null : match(p.getCondition(), negatedCopy(t.getCondition()), result);
		}
		return null;
	}

	private static CtExpression<?> negatedCopy(CtExpression<?> condition) {
		CtExpression<?> copy = condition.clone();
		copy.setParent(condition.getParent());
		CtExpression<?> negated = Negation.negate(copy);
		negated.setParent(condition.getParent());
		return negated;
	}

	private static boolean isNumericLiteral(CtLiteral<?> literal) {
		return literal.getValue() instanceof Number;
	}

	private static boolean sameConvertedNumber(CtLiteral<?> pattern, CtLiteral<?> target) {
		String patternType = conversionType(pattern);
		String targetType = conversionType(target);
		if (patternType == null || !patternType.equals(targetType)) {
			return false;
		}
		Number a = (Number) pattern.getValue();
		Number b = (Number) target.getValue();
		boolean floating = FLOATING.contains(patternType);
		return floating ? Double.compare(a.doubleValue(), b.doubleValue()) == 0 : a.longValue() == b.longValue();
	}

	private static final Set<String> FLOATING = Set.of("double", "float", "java.lang.Double", "java.lang.Float");

	private static String conversionType(CtLiteral<?> literal) {
		if (!literal.getTypeCasts().isEmpty()) {
			return literal.getTypeCasts().get(0).getQualifiedName();
		}
		if (literal.isParentInitialized() && literal.getParent() instanceof CtAbstractInvocation) {
			CtAbstractInvocation<?> invocation = (CtAbstractInvocation<?>) literal.getParent();
			int index = indexOf(invocation.getArguments(), literal);
			List<CtTypeReference<?>> parameters = invocation.getExecutable() == null ? List.of() : invocation.getExecutable().getParameters();
			if (index >= 0 && index < parameters.size() && !(parameters.get(index) instanceof CtArrayTypeReference) && parameters.get(index).isPrimitive()) {
				return parameters.get(index).getQualifiedName();
			}
		}
		return literal.getType() == null ? null : literal.getType().getQualifiedName();
	}

	private static int indexOf(List<?> list, Object element) {
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i) == element) {
				return i;
			}
		}
		return -1;
	}

	private static Bindings matchLocal(CtVariable<?> templateVariable, CtVariable<?> targetVariable, Bindings bindings) {
		if (targetVariable == null) {
			return null;
		}
		CtVariable<?> mapped = bindings.getLocal(templateVariable);
		if (mapped != null) {
			return mapped == targetVariable ? bindings : null;
		}
		if (bindings.isLocalTarget(targetVariable)) {
			return null;
		}
		return bindings.withLocal(templateVariable, targetVariable);
	}

	private static boolean matchesCall(CtExecutableReference<?> p, CtExecutableReference<?> t, CtExpression<?> receiverExpression) {
		if (p.isConstructor()) {
			return matchesConstructor(p, t);
		}
		if (!p.getSimpleName().equals(t.getSimpleName()) || p.getParameters().size() != t.getParameters().size()) {
			return false;
		}
		boolean sameParameters = TypeUnifier.sameErasures(p.getParameters(), t.getParameters());
		if (isSameOrSubtype(t.getDeclaringType(), p.getDeclaringType()) && (sameParameters || overrides(t, p))) {
			return true;
		}
		if (receiverExpression == null || receiverExpression.isImplicit()) {
			return false;
		}
		CtTypeReference<?> receiver = receiverExpression instanceof CtTypeAccess ? ((CtTypeAccess<?>) receiverExpression).getAccessedType() : Expressions.staticType(receiverExpression);
		return receiver != null && isSameOrSubtype(receiver, p.getDeclaringType()) && (sameParameters || overrides(t, p) || overrides(p, t));
	}

	private static boolean isIgnored(CtRole role, CtElement pattern) {
		if (role == CtRole.NAME && pattern instanceof CtLambda) {
			return true;
		}
		if (role == CtRole.EXECUTABLE_REF && (pattern instanceof CtInvocation || pattern instanceof CtExecutableReferenceExpression)) {
			return true;
		}
		switch (role) {
		case POSITION:
		case COMMENT:
		case IS_IMPLICIT:
		case LITERAL_BASE:
			return true;
		case TYPE:
			return isInferredType(pattern);
		default:
			return false;
		}
	}

	private static boolean isInferredType(CtElement element) {
		if (element instanceof CtConstructorCall || element instanceof CtNewArray) {
			return false;
		}
		return element instanceof CtExpression || element instanceof CtVariableReference;
	}

	private Bindings matchValue(ContainerKind kind, Object pattern, Object target, Bindings bindings) {
		switch (kind) {
		case SINGLE:
			if (pattern instanceof CtTypeReference && ((CtTypeReference<?>) pattern).isImplicit()) {
				return bindings;
			}
			if (pattern == null || target == null) {
				return pattern == target ? bindings : null;
			}
			return match(pattern, target, bindings);
		case LIST:
			return matchList((Collection<?>) pattern, (Collection<?>) target, bindings);
		case SET:
			return matchUnordered(explicitItems((Collection<?>) pattern), explicitItems((Collection<?>) target), bindings);
		case MAP:
			return matchMap((Map<?, ?>) pattern, (Map<?, ?>) target, bindings);
		default:
			throw new IllegalStateException("Unexpected container kind " + kind);
		}
	}

	private static List<Object> explicitItems(Collection<?> values) {
		if (values == null) {
			return Collections.emptyList();
		}
		List<Object> result = new ArrayList<>(values.size());
		for (Object value : values) {
			if (!(value instanceof CtElement) || !((CtElement) value).isImplicit()) {
				result.add(value);
			}
		}
		return result;
	}

	Bindings matchList(Collection<?> pattern, Collection<?> target, Bindings bindings) {
		List<Object> patternItems = explicitItems(pattern);
		List<Object> targetItems = explicitItems(target);
		if (patternItems.size() == targetItems.size() && patternItems.stream().noneMatch(this::hasVariableLength)) {
			return matchPairs(patternItems, targetItems, bindings);
		}
		return matchOrdered(patternItems, 0, targetItems, 0, bindings);
	}

	boolean hasVariableLength(Object item) {
		if (!(item instanceof CtElement)) {
			return false;
		}
		Hole hole = index.occurrences().get(item);
		return isStatementPlaceholder(item) || index.groups().containsKey(item) || hole != null && hole.isRepeated() && !index.groupOccurrences().contains(item);
	}

	private Bindings matchPairs(List<Object> pattern, List<Object> target, Bindings bindings) {
		List<Integer> order = new ArrayList<>();
		List<Integer> placeholderItems = new ArrayList<>();
		for (int i = 0; i < pattern.size(); i++) {
			(pattern.get(i) instanceof CtElement && containsPlaceholder((CtElement) pattern.get(i)) ? placeholderItems : order).add(i);
		}
		order.addAll(placeholderItems);
		Bindings result = bindings;
		for (int i : order) {
			result = match(pattern.get(i), target.get(i), result);
			if (result == null) {
				return null;
			}
		}
		return result;
	}

	private Bindings matchOrdered(List<Object> pattern, int patternIndex, List<Object> target, int targetIndex, Bindings bindings) {
		if (patternIndex == pattern.size()) {
			return targetIndex == target.size() ? bindings : null;
		}
		Object item = pattern.get(patternIndex);
		if (isStatementPlaceholder(item)) {
			for (int end = targetIndex; end <= target.size(); end++) {
				Bindings rest = matchOrdered(pattern, patternIndex + 1, target, end, bindings);
				Bindings result = rest == null ? null : matchStatements((CtInvocation<?>) item, target.subList(targetIndex, end), rest);
				if (result != null) {
					return result;
				}
			}
			return null;
		}
		if (item instanceof CtElement && index.groups().containsKey(item)) {
			for (int end = targetIndex + 1; end <= target.size(); end++) {
				Bindings bound = matchGroup((CtElement) item, target.subList(targetIndex, end), bindings);
				Bindings result = bound == null ? null : matchOrdered(pattern, patternIndex + 1, target, end, bound);
				if (result != null) {
					return result;
				}
			}
			return null;
		}
		Hole hole = item instanceof CtElement ? index.occurrences().get(item) : null;
		if (hole != null && hole.isRepeated() && !index.groupOccurrences().contains(item)) {
			for (int end = targetIndex; end <= target.size(); end++) {
				Bindings bound = bindRepeated(hole, target.subList(targetIndex, end), bindings);
				Bindings result = bound == null ? null : matchOrdered(pattern, patternIndex + 1, target, end, bound);
				if (result != null) {
					return result;
				}
			}
			return null;
		}
		if (targetIndex == target.size()) {
			return null;
		}
		Bindings next = match(item, target.get(targetIndex), bindings);
		return next == null ? null : matchOrdered(pattern, patternIndex + 1, target, targetIndex + 1, next);
	}

	private Bindings matchGroup(CtElement group, List<Object> targets, Bindings bindings) {
		List<Hole> holes = index.groups().get(group);
		List<List<CtElement>> values = new ArrayList<>();
		for (int i = 0; i < holes.size(); i++) {
			values.add(new ArrayList<>());
		}
		List<CtVariable<?>> groupLocals = new ArrayList<>();
		for (CtVariable<?> local : index.localDeclarations()) {
			if (local.hasParent(group)) {
				groupLocals.add(local);
			}
		}
		Map<CtVariable<?>, List<String>> localNames = new IdentityHashMap<>();
		Bindings current = bindings;
		for (Object target : targets) {
			Bindings iteration = current;
			for (Hole hole : holes) {
				iteration = iteration.without(hole.getName());
			}
			for (CtVariable<?> local : groupLocals) {
				iteration = iteration.withoutLocal(local);
			}
			iteration = match(group, target, iteration);
			if (iteration == null) {
				return null;
			}
			for (int i = 0; i < holes.size(); i++) {
				if (!iteration.contains(holes.get(i).getName())) {
					return null;
				}
				values.get(i).add(iteration.get(holes.get(i).getName()));
			}
			for (CtVariable<?> local : groupLocals) {
				CtVariable<?> bound = iteration.getLocal(local);
				if (bound != null) {
					localNames.computeIfAbsent(local, key -> new ArrayList<>()).add(bound.getSimpleName());
				}
			}
			current = iteration;
		}
		for (CtVariable<?> local : groupLocals) {
			current = current.withoutLocal(local);
			if (localNames.containsKey(local)) {
				current = current.withLocalNames(local.getSimpleName(), localNames.get(local));
			}
		}
		for (int i = 0; i < holes.size(); i++) {
			String name = holes.get(i).getName();
			if (bindings.contains(name) && !sameCode(bindings.getAll(name), values.get(i))) {
				return null;
			}
			current = current.withAll(name, values.get(i));
		}
		return current;
	}

	private Bindings matchUnordered(List<Object> pattern, List<Object> target, Bindings bindings) {
		if (pattern.size() != target.size()) {
			return null;
		}
		if (pattern.isEmpty()) {
			return bindings;
		}
		Object first = pattern.get(0);
		List<Object> remainingPattern = pattern.subList(1, pattern.size());
		for (int i = 0; i < target.size(); i++) {
			Bindings candidate = match(first, target.get(i), bindings);
			if (candidate != null) {
				List<Object> remainingTarget = new ArrayList<>(target);
				remainingTarget.remove(i);
				Bindings result = matchUnordered(remainingPattern, remainingTarget, candidate);
				if (result != null) {
					return result;
				}
			}
		}
		return null;
	}

	private Bindings matchMap(Map<?, ?> pattern, Map<?, ?> target, Bindings bindings) {
		Map<?, ?> p = pattern == null ? Collections.emptyMap() : pattern;
		Map<?, ?> t = target == null ? Collections.emptyMap() : target;
		if (!p.keySet().equals(t.keySet())) {
			return null;
		}
		Bindings result = bindings;
		for (Map.Entry<?, ?> entry : p.entrySet()) {
			result = match(entry.getValue(), t.get(entry.getKey()), result);
			if (result == null) {
				return null;
			}
		}
		return result;
	}

	private Bindings matchTypeReference(CtTypeReference<?> pattern, CtTypeReference<?> target, Bindings bindings) {
		if (!TypeUnifier.sameErasure(pattern, target)) {
			return null;
		}
		List<CtTypeReference<?>> patternArguments = pattern.getActualTypeArguments();
		List<CtTypeReference<?>> targetArguments = target.getActualTypeArguments();
		if (patternArguments.isEmpty() || targetArguments.isEmpty()) {
			return patternArguments.isEmpty() || patternArguments.stream().allMatch(CtElement::isImplicit) ? bindings : null;
		}
		if (patternArguments.size() != targetArguments.size()) {
			return null;
		}
		Bindings result = bindings;
		for (int i = 0; i < patternArguments.size() && result != null; i++) {
			CtTypeReference<?> argument = patternArguments.get(i);
			if (index.unifier().isTypeVariable(argument) || argument instanceof CtWildcardReference) {
				result = index.unifier().unifyArgument(argument, targetArguments.get(i), result);
			} else if (!argument.isImplicit()) {
				result = match(argument, targetArguments.get(i), result);
			}
		}
		return result;
	}

	private static boolean matchesConstructor(CtExecutableReference<?> pattern, CtExecutableReference<?> target) {
		if (!target.isConstructor() || !TypeUnifier.sameErasure(pattern.getDeclaringType(), target.getDeclaringType())
				|| pattern.getParameters().size() != target.getParameters().size()) {
			return false;
		}
		for (int i = 0; i < pattern.getParameters().size(); i++) {
			CtTypeReference<?> required = pattern.getParameters().get(i);
			CtTypeReference<?> actual = target.getParameters().get(i);
			if (!TypeUnifier.sameErasure(required, actual) && !PrimitiveTypes.widensIntegral(actual, required)) {
				return false;
			}
		}
		return true;
	}

	private static boolean overrides(CtExecutableReference<?> target, CtExecutableReference<?> pattern) {
		try {
			return target.isOverriding(pattern);
		} catch (RuntimeException e) {
			return false;
		}
	}

	private static boolean isSameOrSubtype(CtTypeReference<?> actual, CtTypeReference<?> required) {
		if (required == null) {
			return true;
		}
		if (actual == null) {
			return false;
		}
		String requiredName = TypeUnifier.erasureName(required);
		return TypeUnifier.sameErasure(actual, required) || Object.class.getName().equals(requiredName) || TypeUnifier.isSubtype(actual, requiredName);
	}
}
