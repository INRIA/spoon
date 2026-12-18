/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import spoon.Launcher;
import spoon.SpoonException;
import spoon.metamodel.Metamodel;
import spoon.metamodel.MetamodelProperty;
import spoon.reflect.code.CtAbstractInvocation;
import spoon.reflect.code.CtBlock;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtUnaryOperator;
import spoon.reflect.code.UnaryOperatorKind;
import spoon.reflect.code.CtReturn;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtStatementList;
import spoon.reflect.code.CtVariableAccess;
import spoon.reflect.code.CtVariableWrite;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeParameter;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.meta.ContainerKind;
import spoon.reflect.factory.Factory;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.reference.CtTypeParameterReference;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.reference.CtVariableReference;
import spoon.reflect.visitor.filter.TypeFilter;
import spoon.support.Experimental;

/**
 * One side of a {@link RewriteRule}: an expression or a sequence of statements with holes.
 *
 * <p>The holes are the parameters of the template method. A template only matches code that has the same
 * structure, a hole matches any expression assignable to its type, and several occurrences of a hole must
 * match equal expressions. Variables declared by the template match any variable, consistently, and the
 * after template reuses the matched names. Type variables of the template method and class are bound on
 * first use and checked on every further use. Comments, source positions, implicitness, literal bases and inferred types of
 * expressions are not compared, implicit elements are never matched. A hole occurrence with casts only
 * matches an expression with the same casts and binds the expression without them.
 */
@Experimental
public final class Template {

	/**
	 * The kind of code a template describes.
	 */
	public enum Kind {
		EXPRESSION,
		STATEMENTS
	}

	private static final String GENERATED_TEMPLATE_METHOD = "template";

	private final CtMethod<?> method;
	private final Kind kind;
	private final List<CtElement> pattern;
	private final Map<String, Hole> holes;
	private final Map<CtElement, Hole> occurrences;
	private final Set<CtVariable<?>> localDeclarations;
	private final Map<CtVariableReference<?>, CtVariable<?>> localReferences;
	private final Set<CtTypeParameter> typeVariables;
	private final Set<CtTypeParameterReference> typeVariableReferences;
	private final Map<String, List<Predicate<? super CtExpression<?>>>> conditions;
	private final Map<CtInvocation<?>, PlaceholderMethod> placeholderCalls;
	private final TypeUnifier unifier;
	private final Map<CtElement, List<Hole>> groups;
	private final Set<CtElement> groupOccurrences;
	private final ElementMatcher matcher;

	private final PatternIndex index;

	private Template(CtMethod<?> method, Kind kind, List<CtElement> pattern, Map<String, Hole> holes, Set<CtTypeParameter> typeVariables,
			Map<String, List<Predicate<? super CtExpression<?>>>> conditions, PatternIndex index) {
		this.method = method;
		this.kind = kind;
		this.pattern = pattern;
		this.holes = holes;
		this.typeVariables = typeVariables;
		this.conditions = conditions;
		this.index = index;
		this.occurrences = index.occurrences;
		this.localDeclarations = index.localDeclarations;
		this.localReferences = index.localReferences;
		this.placeholderCalls = index.placeholderCalls;
		this.groups = index.groups;
		this.groupOccurrences = index.groupOccurrences;
		this.unifier = index.unifier;
		this.typeVariableReferences = Collections.newSetFromMap(new IdentityHashMap<>());
		for (CtElement element : pattern) {
			for (CtTypeParameterReference reference : element.getElements(new TypeFilter<>(CtTypeParameterReference.class))) {
				if (unifier.isTypeVariable(reference)) {
					typeVariableReferences.add(reference);
				}
			}
		}
		this.matcher = new ElementMatcher(index, conditions);
	}

	private static void collectGroups(CtMethod<?> method, List<CtElement> pattern, Map<CtElement, Hole> occurrences,
			Map<CtElement, List<Hole>> groups, Set<CtElement> groupOccurrences) {
		for (Map.Entry<CtElement, Hole> occurrence : occurrences.entrySet()) {
			Hole hole = occurrence.getValue();
			if (!hole.isRepeated() || hole.isVarargs() || isListItem(occurrence.getKey())) {
				continue;
			}
			CtElement group = enclosingListItem(occurrence.getKey(), pattern);
			if (group == null) {
				throw new SpoonException("Repeated hole '" + hole.getName() + "' must be a list item, or inside a list item that is repeated, in template method " + describe(method));
			}
			groups.putIfAbsent(group, new ArrayList<>());
		}
		for (Map.Entry<CtElement, Hole> occurrence : occurrences.entrySet()) {
			Hole hole = occurrence.getValue();
			if (!hole.isRepeated() || hole.isVarargs() || !isListItem(occurrence.getKey())) {
				continue;
			}
			CtElement enclosing = enclosingListItem(occurrence.getKey(), pattern);
			if (enclosing == null) {
				continue;
			}
			for (CtElement group : new ArrayList<>(groups.keySet())) {
				if (group != enclosing && group.hasParent(enclosing)) {
					groups.remove(group);
					groups.putIfAbsent(enclosing, new ArrayList<>());
				}
			}
		}
		List<CtElement> candidates = new ArrayList<>(groups.keySet());
		for (CtElement group : candidates) {
			for (CtElement other : candidates) {
				if (other != group && group.hasParent(other)) {
					groups.remove(group);
				}
			}
		}
		for (Map.Entry<CtElement, Hole> occurrence : occurrences.entrySet()) {
			for (Map.Entry<CtElement, List<Hole>> group : groups.entrySet()) {
				if (!occurrence.getKey().hasParent(group.getKey())) {
					continue;
				}
				groupOccurrences.add(occurrence.getKey());
				Hole hole = occurrence.getValue();
				if (hole.isRepeated() && group.getValue().stream().noneMatch(h -> h.getName().equals(hole.getName()))) {
					group.getValue().add(hole);
				}
			}
		}
	}

	private static boolean matchesSwappedBranches(CtMethod<?> method) {
		for (CtAnnotation<?> annotation : method.getAnnotations()) {
			if (BeforeTemplate.class.getName().equals(annotation.getAnnotationType().getQualifiedName())) {
				CtExpression<?> value = annotation.getValues().get("matchSwappedBranches");
				return !(value instanceof CtLiteral) || !Boolean.FALSE.equals(((CtLiteral<?>) value).getValue());
			}
		}
		return true;
	}

	Map<CtInvocation<?>, PlaceholderMethod> getPlaceholderCalls() {
		return placeholderCalls;
	}

	void checkHolesAreBound() {
		for (Hole hole : holes.values()) {
			boolean used = false;
			boolean bound = false;
			for (Map.Entry<CtElement, Hole> occurrence : occurrences.entrySet()) {
				if (occurrence.getValue().getName().equals(hole.getName())) {
					used = true;
					bound |= placeholderCalls.keySet().stream().noneMatch(call -> occurrence.getKey().hasParent(call));
				}
			}
			if (used && !bound) {
				throw new SpoonException("Hole '" + hole.getName() + "' of template method " + describe(method)
						+ " is only used in arguments of placeholder methods, it must also be used outside of them");
			}
		}
	}

	private static boolean isListItem(CtElement element) {
		if (!element.isParentInitialized()) {
			return false;
		}
		MetamodelProperty property = Metamodel.getInstance().getConcept(element.getParent().getClass()).getProperty(element.getRoleInParent());
		return property != null && property.getContainerKind() == ContainerKind.LIST;
	}

	private static CtElement enclosingListItem(CtElement element, List<CtElement> roots) {
		CtElement current = element;
		while (current.isParentInitialized() && !isRoot(current, roots)) {
			current = current.getParent();
			if (isRoot(current, roots)) {
				return null;
			}
			if (isListItem(current)) {
				return current;
			}
		}
		return null;
	}

	private static boolean isRoot(CtElement element, List<CtElement> roots) {
		for (CtElement root : roots) {
			if (root == element) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Creates a template from a template method. A body consisting of a single {@code return expression;}
	 * describes that expression, any other body describes its statements.
	 *
	 * @param templateMethod the template method, its parameters are the holes of the template
	 * @return the template
	 * @throws SpoonException if the method is not a valid template
	 */
	public static Template of(CtMethod<?> templateMethod) {
		CtExpression<?> returned = returnedExpression(body(templateMethod));
		if (returned == null) {
			return ofStatements(templateMethod);
		}
		return create(templateMethod, Kind.EXPRESSION, List.of(returned));
	}

	/**
	 * Creates a statements template from a template method, even if its body is a single {@code return} statement.
	 *
	 * @param templateMethod the template method, its parameters are the holes of the template
	 * @return the template
	 * @throws SpoonException if the method is not a valid template
	 */
	public static Template ofStatements(CtMethod<?> templateMethod) {
		return create(templateMethod, Kind.STATEMENTS, List.copyOf(body(templateMethod).getStatements()));
	}

	static boolean isExpressionTemplate(CtMethod<?> templateMethod) {
		return returnedExpression(body(templateMethod)) != null;
	}

	private static CtBlock<?> body(CtMethod<?> templateMethod) {
		CtBlock<?> body = templateMethod.getBody();
		if (body == null || body.getStatements().isEmpty()) {
			throw new SpoonException("Template method " + describe(templateMethod) + " must have a non empty body");
		}
		return body;
	}

	private static Template create(CtMethod<?> templateMethod, Kind kind, List<CtElement> pattern) {
		CtBlock<?> body = templateMethod.getBody();
		Map<String, Hole> holes = new LinkedHashMap<>();
		for (CtParameter<?> parameter : templateMethod.getParameters()) {
			boolean repeated = RewriteRule.hasAnnotation(parameter, RewriteRule.REPEATED_ANNOTATIONS);
			holes.put(parameter.getSimpleName(), new Hole(parameter.getSimpleName(), parameter.getType(), repeated));
		}
		Map<CtElement, Hole> occurrences = new IdentityHashMap<>();
		for (CtVariableAccess<?> access : body.getElements(new TypeFilter<>(CtVariableAccess.class))) {
			CtParameter<?> parameter = holeParameter(templateMethod, access);
			if (parameter == null) {
				continue;
			}
			if (access instanceof CtVariableWrite) {
				throw new SpoonException("Hole '" + parameter.getSimpleName() + "' is assigned in template method " + describe(templateMethod) + ", holes can only be read");
			}
			Hole hole = holes.get(parameter.getSimpleName());
			if (TemplateCalls.is(access.getParent(), "asVarargs")) {
				Hole varargs = hole.asVarargs();
				holes.put(hole.getName(), varargs);
				occurrences.put(access.getParent(), varargs);
				continue;
			}
			if (hole.isRepeated()) {
				checkRepeatedOccurrence(templateMethod, hole, access);
			}
			occurrences.put(access, hole);
		}
		Map<CtInvocation<?>, PlaceholderMethod> placeholderCalls = placeholderCalls(templateMethod, body);
		Set<CtVariable<?>> localDeclarations = Collections.newSetFromMap(new IdentityHashMap<>());
		localDeclarations.addAll(body.getElements(new TypeFilter<>(CtVariable.class)));
		Map<CtVariableReference<?>, CtVariable<?>> localReferences = new IdentityHashMap<>();
		for (CtVariableReference<?> reference : body.getElements(new TypeFilter<>(CtVariableReference.class))) {
			CtVariable<?> declaration = reference.getDeclaration();
			if (declaration != null && localDeclarations.contains(declaration)) {
				localReferences.put(reference, declaration);
			}
		}
		Set<CtTypeParameter> typeVariables = Collections.newSetFromMap(new IdentityHashMap<>());
		typeVariables.addAll(templateMethod.getFormalCtTypeParameters());
		if (templateMethod.getDeclaringType() != null) {
			typeVariables.addAll(templateMethod.getDeclaringType().getFormalCtTypeParameters());
		}
		Map<String, List<Predicate<? super CtExpression<?>>>> conditions = new LinkedHashMap<>();
		for (CtParameter<?> parameter : templateMethod.getParameters()) {
			List<Predicate<? super CtExpression<?>>> parameterConditions = HoleConditions.read(templateMethod, parameter);
			if (!parameterConditions.isEmpty()) {
				conditions.put(parameter.getSimpleName(), parameterConditions);
			}
		}
		Map<CtElement, List<Hole>> groups = new IdentityHashMap<>();
		Set<CtElement> groupOccurrences = Collections.newSetFromMap(new IdentityHashMap<>());
		collectGroups(templateMethod, pattern, occurrences, groups, groupOccurrences);
		PatternIndex index = new PatternIndex(occurrences, localDeclarations, localReferences, placeholderCalls, groups, groupOccurrences,
				new TypeUnifier(typeVariables), matchesSwappedBranches(templateMethod));
		return new Template(templateMethod, kind, pattern, Collections.unmodifiableMap(holes), typeVariables, Collections.unmodifiableMap(conditions), index);
	}

	private static Map<CtInvocation<?>, PlaceholderMethod> placeholderCalls(CtMethod<?> templateMethod, CtBlock<?> body) {
		Map<CtInvocation<?>, PlaceholderMethod> result = new IdentityHashMap<>();
		CtType<?> templateType = templateMethod.getDeclaringType();
		if (templateType == null) {
			return result;
		}
		Map<String, PlaceholderMethod> placeholders = new HashMap<>();
		for (CtMethod<?> candidate : templateType.getMethods()) {
			PlaceholderMethod placeholder = PlaceholderMethod.read(candidate);
			if (placeholder != null) {
				placeholders.put(candidate.getSimpleName() + "/" + candidate.getParameters().size(), placeholder);
			}
		}
		if (placeholders.isEmpty()) {
			return result;
		}
		for (CtInvocation<?> invocation : body.getElements(new TypeFilter<>(CtInvocation.class))) {
			CtExecutableReference<?> executable = invocation.getExecutable();
			boolean local = executable.getDeclaringType() == null
					|| templateType.getQualifiedName().equals(executable.getDeclaringType().getQualifiedName());
			PlaceholderMethod placeholder = placeholders.get(executable.getSimpleName() + "/" + invocation.getArguments().size());
			if (local && placeholder != null && (invocation.getTarget() == null || invocation.getTarget().isImplicit())) {
				result.put(invocation, placeholder);
			}
		}
		return result;
	}

	/**
	 * Returns a copy of this template where the hole {@code name} only matches expressions accepted by {@code condition}.
	 *
	 * @param name the name of a hole of this template
	 * @param condition the additional condition, the conditions of a hole must all be satisfied
	 * @return the restricted template, this instance is not modified
	 * @throws SpoonException if the template has no such hole
	 */
	public Template where(String name, Predicate<? super CtExpression<?>> condition) {
		if (!holes.containsKey(name)) {
			throw new SpoonException("Template " + describe(method) + " has no hole '" + name + "'");
		}
		Map<String, List<Predicate<? super CtExpression<?>>>> copy = new LinkedHashMap<>(conditions);
		List<Predicate<? super CtExpression<?>>> holeConditions = new ArrayList<>(copy.getOrDefault(name, List.of()));
		holeConditions.add(condition);
		copy.put(name, List.copyOf(holeConditions));
		return new Template(method, kind, pattern, holes, typeVariables, Collections.unmodifiableMap(copy), index);
	}

	Set<String> getDeclaredLocalNames() {
		Set<String> names = new HashSet<>();
		for (CtVariable<?> declaration : localDeclarations) {
			names.add(declaration.getSimpleName());
		}
		return names;
	}

	boolean hasHole(String name) {
		return holes.containsKey(name);
	}

	boolean containsAnyOf() {
		for (CtElement element : pattern) {
			if (ElementMatcher.isAnyOf(element) || !element.getElements(ElementMatcher::isAnyOf).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	Template negated() {
		if (kind != Kind.EXPRESSION) {
			throw new SpoonException("Only expression templates can be negated, " + describe(method) + " is not");
		}
		CtMethod<?> copy = method.clone();
		copy.setParent(method.getParent());
		CtReturn<?> returnStatement = (CtReturn<?>) copy.getBody().getStatement(0);
		CtExpression<?> returned = returnStatement.getReturnedExpression();
		returned.setParent(null);
		returnStatement.setReturnedExpression((CtExpression) Negation.negate(returned));
		return of(copy).where(conditions);
	}

	private Template where(Map<String, List<Predicate<? super CtExpression<?>>>> additional) {
		Template result = this;
		for (Map.Entry<String, List<Predicate<? super CtExpression<?>>>> entry : additional.entrySet()) {
			for (Predicate<? super CtExpression<?>> condition : entry.getValue()) {
				if (!HoleConditions.isAnnotationCondition(condition)) {
					result = result.where(entry.getKey(), condition);
				}
			}
		}
		return result;
	}

	Set<String> getRequiredExecutableNames() {
		Set<String> names = new HashSet<>();
		for (CtElement element : pattern) {
			collectRequiredExecutableNames(element, names);
		}
		return names;
	}

	private void collectRequiredExecutableNames(CtElement element, Set<String> names) {
		if (ElementMatcher.isAnyOf(element) || placeholderCalls.containsKey(element) || TemplateCalls.is(element, "clazz")) {
			return;
		}
		if (element instanceof CtAbstractInvocation && !TemplateCalls.isAny(element)) {
			CtExecutableReference<?> executable = ((CtAbstractInvocation<?>) element).getExecutable();
			if (executable != null) {
				names.add(executable.getSimpleName());
			}
		}
		for (CtElement child : element.getDirectChildren()) {
			collectRequiredExecutableNames(child, names);
		}
	}

	private static void checkRepeatedOccurrence(CtMethod<?> templateMethod, Hole hole, CtVariableAccess<?> access) {
		if (!access.getTypeCasts().isEmpty()) {
			throw new SpoonException("Repeated hole '" + hole.getName() + "' is cast in template method " + describe(templateMethod) + ", which is not supported");
		}
	}

	/**
	 * Creates an expression template from source code.
	 *
	 * @param code the expression, types must be qualified unless they are in {@code java.lang}
	 * @param holeTypes the source code of the type of each hole by hole name
	 * @return the template
	 */
	public static Template parseExpression(String code, Map<String, String> holeTypes) {
		return parse("Object", "return " + code + ";", holeTypes);
	}

	/**
	 * Creates a statements template from source code.
	 *
	 * @param code the statements, types must be qualified unless they are in {@code java.lang}
	 * @param holeTypes the source code of the type of each hole by hole name
	 * @return the template
	 */
	public static Template parseStatements(String code, Map<String, String> holeTypes) {
		return parse("void", code, holeTypes);
	}

	private static Template parse(String returnType, String body, Map<String, String> holeTypes) {
		CtMethod<?> method = parseMethod(returnType, body, holeTypes);
		return "void".equals(returnType) ? ofStatements(method) : of(method);
	}

	private static CtMethod<?> parseMethod(String returnType, String body, Map<String, String> holeTypes) {
		String parameters = holeTypes.entrySet().stream()
				.map(e -> e.getValue() + " " + e.getKey())
				.collect(Collectors.joining(", "));
		String source = "class SpoonRewriteTemplate { " + returnType + " " + GENERATED_TEMPLATE_METHOD + "(" + parameters + ") {\n" + body + "\n} }";
		return Launcher.parseClass(source).getMethodsByName(GENERATED_TEMPLATE_METHOD).get(0);
	}

	private static CtExpression<?> returnedExpression(CtBlock<?> body) {
		if (body.getStatements().size() == 1 && body.getStatement(0) instanceof CtReturn) {
			return ((CtReturn<?>) body.getStatement(0)).getReturnedExpression();
		}
		return null;
	}

	private static CtParameter<?> holeParameter(CtMethod<?> method, CtVariableAccess<?> access) {
		if (access.getVariable() == null) {
			return null;
		}
		CtElement declaration = access.getVariable().getDeclaration();
		for (CtParameter<?> parameter : method.getParameters()) {
			if (parameter == declaration) {
				return parameter;
			}
		}
		return null;
	}

	static String describe(CtMethod<?> method) {
		CtType<?> type = method.getDeclaringType();
		return (type == null ? "" : type.getQualifiedName() + "#") + method.getSignature();
	}

	public Kind getKind() {
		return kind;
	}

	/**
	 * @return the holes in the order of the parameters of the template method
	 */
	public List<Hole> getHoles() {
		return List.copyOf(holes.values());
	}

	public CtMethod<?> getTemplateMethod() {
		return method;
	}

	List<CtElement> getPattern() {
		return pattern;
	}

	boolean usesHole(String name) {
		return occurrences.values().stream().anyMatch(hole -> hole.getName().equals(name));
	}

	/**
	 * Matches a single element against this template. For a statements template, the template must consist of
	 * exactly one statement.
	 *
	 * @param candidate the element to match
	 * @return the match, or empty if the element does not match
	 */
	public Optional<Match> match(CtElement candidate) {
		if (pattern.size() != 1) {
			throw new SpoonException("Template " + describe(method) + " matches " + pattern.size() + " statements, use match(List)");
		}
		return match(List.of(candidate));
	}

	/**
	 * Matches consecutive statements against this statements template.
	 *
	 * @param candidates the statements to match, there must be as many as the template has
	 * @return the match, or empty if the statements do not match
	 */
	public Optional<Match> match(List<? extends CtElement> candidates) {
		if (candidates.isEmpty() || candidates.size() != pattern.size() && !hasVariableLength()
				|| candidates.get(0).isImplicit() || isInsideTemplateType(candidates.get(0))) {
			return Optional.empty();
		}
		if (kind == Kind.EXPRESSION && !(candidates.get(0) instanceof CtExpression)) {
			return Optional.empty();
		}
		Bindings bindings = matcher.matchList(pattern, candidates, Bindings.empty());
		if (bindings != null && kind == Kind.EXPRESSION && method.getType() != null && candidates.get(0) instanceof CtExpression && hasUnboundTypeVariable(method.getType(), bindings)) {
			CtTypeReference<?> actual = Hole.staticType((CtExpression<?>) candidates.get(0));
			Bindings typed = actual == null ? null : unifier.accept(method.getType(), actual, bindings);
			if (typed != null) {
				bindings = typed;
			}
		}
		if (bindings == null || !unifier.boundsHold(bindings)) {
			return Optional.empty();
		}
		return Optional.of(new Match(this, new ArrayList<>(candidates), bindings));
	}

	/**
	 * Finds all matches of this template below and including {@code root}. Matches of an expression template may
	 * be nested, matches of a statements template in the same statement list do not overlap.
	 *
	 * @param root the root of the searched tree
	 * @return the matches in depth first order
	 */
	public List<Match> findMatches(CtElement root) {
		List<Match> result = new ArrayList<>();
		if (kind == Kind.EXPRESSION) {
			for (CtExpression<?> expression : root.getElements(new TypeFilter<>(CtExpression.class))) {
				match(List.of(expression)).ifPresent(result::add);
			}
		} else {
			for (CtStatementList list : root.getElements(new TypeFilter<>(CtStatementList.class))) {
				result.addAll(findMatches(list.getStatements()));
			}
		}
		return result;
	}

	List<Match> findMatches(List<CtStatement> statements) {
		List<Match> result = new ArrayList<>();
		int i = 0;
		while (i < statements.size()) {
			Optional<Match> match = matchPrefix(statements.subList(i, statements.size()));
			if (match.isPresent()) {
				result.add(match.get());
				i += match.get().getMatchedElements().size();
			} else {
				i++;
			}
		}
		return result;
	}

	/**
	 * Matches the first statements of {@code statements}. A placeholder or repeated hole at the top level of the
	 * template takes as many statements as possible.
	 *
	 * @param statements the statements following a position in a statement list
	 * @return the match of the longest possible prefix, or empty
	 */
	Optional<Match> matchPrefix(List<? extends CtElement> statements) {
		if (!hasVariableLength()) {
			return pattern.size() > statements.size() ? Optional.empty() : match(statements.subList(0, pattern.size()));
		}
		for (int end = statements.size(); end > 0; end--) {
			Optional<Match> match = match(statements.subList(0, end));
			if (match.isPresent()) {
				return match;
			}
		}
		return Optional.empty();
	}

	private boolean hasVariableLength() {
		return kind == Kind.STATEMENTS && pattern.stream().anyMatch(matcher::hasVariableLength);
	}

	private boolean isInsideTemplateType(CtElement element) {
		CtType<?> templateType = method.getDeclaringType();
		return templateType != null && (element == templateType || element.hasParent(templateType));
	}

	/**
	 * Generates the code of this template, with every hole replaced by a clone of its bound value.
	 * The generated elements have no source position and belong to {@code factory}.
	 *
	 * @param factory the factory of the model the generated code is inserted into
	 * @param bindings a value for every hole used by this template
	 * @return the generated expression, or the generated statements
	 * @throws SpoonException if a used hole has no value
	 */
	public List<CtElement> generate(Factory factory, Bindings bindings) {
		for (Hole hole : occurrences.values()) {
			if (!bindings.contains(hole.getName())) {
				throw new SpoonException("Template " + describe(method) + " needs a value for hole '" + hole.getName() + "'");
			}
		}
		List<CtElement> result = new ArrayList<>(pattern.size());
		for (CtElement element : pattern) {
			result.addAll(generate(element, factory, bindings));
		}
		return result;
	}

	private List<CtElement> generate(CtElement element, Factory factory, Bindings bindings) {
		CtElement copy = element.clone();
		Map<CtElement, CtElement> copies = new IdentityHashMap<>();
		pairCopies(element, copy, copies);
		for (CtElement generated : copy.getElements(new TypeFilter<>(CtElement.class))) {
			generated.setFactory(factory);
			generated.setPosition(SourcePosition.NOPOSITION);
		}
		renameLocals(copies, bindings);
		substituteTypeVariables(copies, bindings);
		expandGroups(copies, bindings);
		CtElement result = copy;
		for (Map.Entry<CtElement, Hole> occurrence : occurrences.entrySet()) {
			if (groupOccurrences.contains(occurrence.getKey())) {
				continue;
			}
			if (copies.get(occurrence.getKey()) == copy && occurrence.getValue().isRepeated()) {
				throw new SpoonException("Template " + describe(method) + " cannot generate a repeated hole on its own");
			}
			CtElement placeholder = copies.get(occurrence.getKey());
			if (placeholder == null) {
				continue;
			}
			Hole hole = occurrence.getValue();
			if (hole.isRepeated()) {
				insertAll(placeholder, bindings.getAll(hole.getName()));
				continue;
			}
			CtElement value = bindings.get(hole.getName()).clone();
			copyCasts(placeholder, value);
			if (placeholder == copy) {
				result = value;
			} else {
				placeholder.replace(value);
			}
		}
		List<CtElement> generated = new ArrayList<>();
		for (CtElement instance : instantiatePlaceholders(copies, result, bindings)) {
			generated.add(removeDoubleNegations(TemplateCallExpansion.expand(instance, bindings)));
		}
		return generated;
	}

	private void expandGroups(Map<CtElement, CtElement> copies, Bindings bindings) {
		for (Map.Entry<CtElement, List<Hole>> group : groups.entrySet()) {
			CtElement groupCopy = copies.get(group.getKey());
			if (groupCopy == null || group.getValue().isEmpty()) {
				continue;
			}
			int count = bindings.getAll(group.getValue().get(0).getName()).size();
			for (Hole hole : group.getValue()) {
				if (bindings.getAll(hole.getName()).size() != count) {
					throw new SpoonException("Repeated holes of one group in " + describe(method) + " are bound to different numbers of values");
				}
			}
			List<CtElement> instances = new ArrayList<>(count);
			for (int i = 0; i < count; i++) {
				CtElement instance = groupCopy.clone();
				Map<CtElement, CtElement> pairs = new IdentityHashMap<>();
				pairCopies(groupCopy, instance, pairs);
				for (Map.Entry<CtElement, Hole> occurrence : occurrences.entrySet()) {
					if (!occurrence.getKey().hasParent(group.getKey())) {
						continue;
					}
					CtElement target = pairs.get(copies.get(occurrence.getKey()));
					if (target == null) {
						continue;
					}
					Hole hole = occurrence.getValue();
					CtElement value = (hole.isRepeated() ? bindings.getAll(hole.getName()).get(i) : bindings.get(hole.getName())).clone();
					copyCasts(target, value);
					target.replace(value);
				}
				renameGroupLocals(group.getKey(), copies, pairs, bindings, count, i);
				instances.add(instance);
			}
			if (instances.isEmpty()) {
				groupCopy.delete();
			} else {
				groupCopy.replace(instances);
			}
		}
	}

	private void renameGroupLocals(CtElement group, Map<CtElement, CtElement> copies, Map<CtElement, CtElement> pairs, Bindings bindings, int count, int index) {
		for (CtVariable<?> local : localDeclarations) {
			List<String> names = bindings.getLocalNames(local.getSimpleName());
			if (names.size() != count || !local.hasParent(group)) {
				continue;
			}
			CtElement declaration = pairs.get(copies.get(local));
			if (declaration instanceof CtVariable) {
				((CtVariable<?>) declaration).setSimpleName(names.get(index));
			}
			for (Map.Entry<CtVariableReference<?>, CtVariable<?>> reference : localReferences.entrySet()) {
				CtElement copy = pairs.get(copies.get(reference.getKey()));
				if (reference.getValue() == local && copy instanceof CtVariableReference) {
					((CtVariableReference<?>) copy).setSimpleName(names.get(index));
				}
			}
		}
	}

	private static CtElement removeDoubleNegations(CtElement root) {
		CtElement result = root;
		List<CtUnaryOperator<?>> operators = root.getElements(new TypeFilter<>(CtUnaryOperator.class));
		for (int i = operators.size() - 1; i >= 0; i--) {
			CtUnaryOperator<?> outer = operators.get(i);
			if (outer.getKind() == UnaryOperatorKind.NOT && outer.getTypeCasts().isEmpty() && outer.getOperand() instanceof CtUnaryOperator
					&& ((CtUnaryOperator<?>) outer.getOperand()).getKind() == UnaryOperatorKind.NOT && outer.getOperand().getTypeCasts().isEmpty()) {
				CtExpression<?> inner = ((CtUnaryOperator<?>) outer.getOperand()).getOperand().clone();
				if (outer == result) {
					result = inner;
				} else {
					outer.replace(inner);
				}
			}
		}
		return result;
	}

	private List<CtElement> instantiatePlaceholders(Map<CtElement, CtElement> copies, CtElement root, Bindings bindings) {
		List<CtInvocation<?>> calls = new ArrayList<>();
		for (CtInvocation<?> call : placeholderCalls.keySet()) {
			CtElement copy = copies.get(call);
			if (copy != null) {
				calls.add((CtInvocation<?>) copy);
			}
		}
		calls.sort((a, b) -> Integer.compare(depth(b), depth(a)));
		CtElement result = root;
		for (CtInvocation<?> call : calls) {
			PlaceholderMethod placeholder = placeholderCalls.get(originalOf(copies, call));
			Bindings.PlaceholderValue value = bindings.getPlaceholder(placeholder.getName());
			if (value == null) {
				throw new SpoonException("Template " + describe(method) + " needs a value for placeholder " + placeholder.getName());
			}
			if (value.statements != null) {
				List<CtStatement> instances = new ArrayList<>();
				for (CtElement statement : value.statements) {
					instances.add((CtStatement) instantiate(statement, value.arguments, call.getArguments()));
				}
				if (call == result) {
					return new ArrayList<>(instances);
				} else if (instances.isEmpty()) {
					call.delete();
				} else {
					call.replace(instances);
				}
				continue;
			}
			CtExpression<?> instance = (CtExpression<?>) instantiate(value.expression, value.arguments, call.getArguments());
			copyCasts(call, instance);
			CtElement replaced = call;
			if (call != result && isNegation(call.getParent()) && Negation.isSimplyNegatable(instance)) {
				replaced = call.getParent();
				instance = Negation.negate(instance);
			}
			if (replaced == result) {
				result = instance;
			} else {
				replaced.replace(instance);
			}
		}
		return List.of(result);
	}

	private boolean hasUnboundTypeVariable(CtTypeReference<?> type, Bindings bindings) {
		for (CtTypeReference<?> reference : type.getElements(new TypeFilter<>(CtTypeReference.class))) {
			if (unifier.isTypeVariable(reference) && !bindings.getType(reference.getSimpleName()).isPresent()) {
				return true;
			}
		}
		return unifier.isTypeVariable(type) && !bindings.getType(type.getSimpleName()).isPresent();
	}

	private static boolean isNegation(CtElement element) {
		return element instanceof CtUnaryOperator && ((CtUnaryOperator<?>) element).getKind() == UnaryOperatorKind.NOT && ((CtUnaryOperator<?>) element).getTypeCasts().isEmpty();
	}

	private static CtElement originalOf(Map<CtElement, CtElement> copies, CtElement copy) {
		for (Map.Entry<CtElement, CtElement> entry : copies.entrySet()) {
			if (entry.getValue() == copy) {
				return entry.getKey();
			}
		}
		return null;
	}

	private static int depth(CtElement element) {
		int depth = 0;
		CtElement current = element;
		while (current.isParentInitialized()) {
			current = current.getParent();
			depth++;
		}
		return depth;
	}

	@SuppressWarnings("unchecked")
	private static CtElement instantiate(CtElement original, List<Object> uses, List<CtExpression<?>> arguments) {
		CtElement clone = original.clone();
		Map<CtElement, CtElement> pairs = new IdentityHashMap<>();
		pairCopies(original, clone, pairs);
		CtElement result = clone;
		for (int i = 0; i < uses.size() && i < arguments.size(); i++) {
			for (CtElement use : (List<CtElement>) uses.get(i)) {
				CtExpression<?> replacement = arguments.get(i).clone();
				CtElement target = pairs.get(use);
				if (target == clone) {
					result = replacement;
				} else if (target != null && target.isParentInitialized()) {
					target.replace(replacement);
				}
			}
		}
		return result;
	}

	private void renameLocals(Map<CtElement, CtElement> copies, Bindings bindings) {
		for (CtVariable<?> declaration : localDeclarations) {
			CtElement copy = copies.get(declaration);
			if (copy != null) {
				bindings.getLocalName(declaration.getSimpleName()).ifPresent(((CtVariable<?>) copy)::setSimpleName);
			}
		}
		for (Map.Entry<CtVariableReference<?>, CtVariable<?>> reference : localReferences.entrySet()) {
			CtElement copy = copies.get(reference.getKey());
			if (copy != null) {
				bindings.getLocalName(reference.getValue().getSimpleName()).ifPresent(((CtVariableReference<?>) copy)::setSimpleName);
			}
		}
	}

	boolean bindsTypeVariables(Bindings bindings) {
		for (CtTypeParameterReference reference : typeVariableReferences) {
			if (bindings.getType(reference.getSimpleName()).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	private void substituteTypeVariables(Map<CtElement, CtElement> copies, Bindings bindings) {
		for (CtTypeParameterReference reference : typeVariableReferences) {
			CtElement copy = copies.get(reference);
			if (copy != null) {
				bindings.getType(reference.getSimpleName()).ifPresent(type -> {
					CtTypeReference<?> substituted = type.isPrimitive() && copy.getParent() instanceof CtTypeReference ? type.box() : type.clone();
					if (copy.isImplicit()) {
						substituted.setImplicit(true);
					}
					copy.replace(substituted);
				});
			}
		}
	}

	private static void insertAll(CtElement placeholder, List<CtElement> values) {
		List<CtElement> copies = new ArrayList<>(values.size());
		for (CtElement value : values) {
			copies.add(value.clone());
		}
		if (copies.isEmpty()) {
			placeholder.delete();
		} else {
			placeholder.replace(copies);
		}
	}

	private static void copyCasts(CtElement placeholder, CtElement value) {
		if (placeholder instanceof CtExpression && value instanceof CtExpression) {
			for (CtTypeReference<?> cast : ((CtExpression<?>) placeholder).getTypeCasts()) {
				((CtExpression<?>) value).addTypeCast(cast.clone());
			}
		}
	}

	private static void pairCopies(CtElement original, CtElement copy, Map<CtElement, CtElement> copies) {
		copies.put(original, copy);
		List<CtElement> originalChildren = original.getDirectChildren();
		List<CtElement> copyChildren = copy.getDirectChildren();
		if (originalChildren.size() != copyChildren.size()) {
			throw new SpoonException("The clone of " + original + " has a different structure");
		}
		for (int i = 0; i < originalChildren.size(); i++) {
			pairCopies(originalChildren.get(i), copyChildren.get(i), copies);
		}
	}

	@Override
	public String toString() {
		return describe(method);
	}
}
