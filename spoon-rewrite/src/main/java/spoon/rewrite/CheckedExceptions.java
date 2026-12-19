/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import spoon.SpoonException;
import spoon.reflect.code.CtAbstractInvocation;
import spoon.reflect.code.CtExecutableReferenceExpression;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtReturn;
import spoon.reflect.code.CtCatch;
import spoon.reflect.code.CtCatchVariable;
import spoon.reflect.code.CtLambda;
import spoon.reflect.code.CtThrow;
import spoon.reflect.code.CtTry;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtFormalTypeDeclarer;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.declaration.CtTypeParameter;
import spoon.reflect.declaration.CtType;
import spoon.reflect.path.CtRole;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.reference.CtTypeParameterReference;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.filter.TypeFilter;

final class CheckedExceptions {
	private static final String THROWABLE = Throwable.class.getName();
	private static final String RUNTIME_EXCEPTION = RuntimeException.class.getName();
	private static final String ERROR = Error.class.getName();

	private CheckedExceptions() {
	}

	static boolean preserved(List<CtElement> matched, List<CtElement> replacement) {
		Map<String, CtTypeReference<?>> before = thrown(matched);
		Map<String, CtTypeReference<?>> after = thrown(replacement);
		if (before == null || after == null || before.keySet().equals(after.keySet())) {
			return true;
		}
		for (Map.Entry<String, CtTypeReference<?>> added : after.entrySet()) {
			if (!before.containsKey(added.getKey()) && !isHandled(matched.get(0), added.getValue())) {
				return false;
			}
		}
		for (Map.Entry<String, CtTypeReference<?>> removed : before.entrySet()) {
			if (!after.containsKey(removed.getKey()) && hasSpecificHandler(matched, removed.getValue())) {
				return false;
			}
		}
		return true;
	}

	private static Map<String, CtTypeReference<?>> thrown(List<? extends CtElement> roots) {
		Map<String, CtTypeReference<?>> result = new LinkedHashMap<>();
		for (CtElement root : roots) {
			List<CtElement> sources = new ArrayList<>();
			sources.addAll(root.getElements(new TypeFilter<>(CtAbstractInvocation.class)));
			sources.addAll(root.getElements(new TypeFilter<>(CtThrow.class)));
			for (CtElement source : sources) {
				if (isNested(source, root)) {
					continue;
				}
				List<CtTypeReference<?>> types = thrownBy(source);
				if (types == null) {
					return null;
				}
				for (CtTypeReference<?> type : types) {
					if (isChecked(type) && !isCaughtWithin(source, root, type)) {
						result.putIfAbsent(TypeUnifier.erasureName(type), type);
					}
				}
			}
		}
		return result;
	}

	private static List<CtTypeReference<?>> thrownBy(CtElement source) {
		if (source instanceof CtThrow) {
			CtTypeReference<?> type = Expressions.staticType(((CtThrow) source).getThrownExpression());
			return type == null ? null : List.of(type);
		}
		CtAbstractInvocation<?> invocation = (CtAbstractInvocation<?>) source;
		CtExecutableReference<?> executable = invocation.getExecutable();
		if (executable == null) {
			return null;
		}
		CtExecutable<?> declaration;
		try {
			declaration = executable.getExecutableDeclaration();
		} catch (SpoonException e) {
			return null;
		}
		if (declaration == null) {
			return null;
		}
		List<CtTypeReference<?>> result = new ArrayList<>();
		for (CtTypeReference<?> type : declaration.getThrownTypes()) {
			CtTypeReference<?> resolved = resolve(type, invocation, declaration);
			if (resolved == null) {
				return null;
			}
			result.add(resolved);
		}
		return result;
	}

	private static CtTypeReference<?> resolve(CtTypeReference<?> type, CtAbstractInvocation<?> invocation, CtExecutable<?> declaration) {
		CtTypeParameter formal = formalOf(type, declaration);
		if (formal == null) {
			return type instanceof CtTypeParameterReference ? null : type;
		}
		CtTypeReference<?> variable = formal.getReference();
		List<CtTypeParameter> formals = ((CtFormalTypeDeclarer) declaration).getFormalCtTypeParameters();
		List<CtTypeReference<?>> arguments = invocation.getExecutable().getActualTypeArguments();
		int index = formals.indexOf(formal);
		if (arguments.size() == formals.size() && !(arguments.get(index) instanceof CtTypeParameterReference)) {
			return arguments.get(index);
		}
		List<CtParameter<?>> parameters = declaration.getParameters();
		for (int i = 0; i < parameters.size() && i < invocation.getArguments().size(); i++) {
			CtTypeReference<?> parameterType = parameters.get(i).getType();
			if (parameterType == null || !mentions(parameterType, variable.getSimpleName())) {
				continue;
			}
			CtTypeReference<?> produced = producedType(invocation.getArguments().get(i));
			if (produced != null) {
				return produced;
			}
		}
		return null;
	}

	private static CtTypeParameter formalOf(CtTypeReference<?> thrown, CtExecutable<?> declaration) {
		if (!(declaration instanceof CtFormalTypeDeclarer)) {
			return null;
		}
		for (CtTypeParameter formal : ((CtFormalTypeDeclarer) declaration).getFormalCtTypeParameters()) {
			CtTypeReference<?> bound = formal.getSuperclass();
			boolean erased = !(thrown instanceof CtTypeParameterReference) && bound != null && thrown.getQualifiedName().equals(TypeUnifier.erasureName(bound));
			if (formal.getSimpleName().equals(thrown.getSimpleName()) || erased) {
				return formal;
			}
		}
		return null;
	}

	private static boolean mentions(CtTypeReference<?> type, String variable) {
		return type.getElements(new TypeFilter<>(CtTypeParameterReference.class)).stream()
				.anyMatch(reference -> variable.equals(reference.getSimpleName()) || reference.getBoundingType() != null && variable.equals(reference.getBoundingType().getSimpleName()));
	}

	private static CtTypeReference<?> producedType(CtExpression<?> argument) {
		if (argument instanceof CtExecutableReferenceExpression) {
			CtExecutableReference<?> reference = ((CtExecutableReferenceExpression<?, ?>) argument).getExecutable();
			return reference.isConstructor() ? reference.getDeclaringType() : reference.getType();
		}
		if (argument instanceof CtLambda) {
			CtLambda<?> lambda = (CtLambda<?>) argument;
			if (lambda.getExpression() != null) {
				return Expressions.staticType(lambda.getExpression());
			}
			List<CtReturn<?>> returns = lambda.getElements(new TypeFilter<>(CtReturn.class));
			return returns.isEmpty() || returns.get(0).getReturnedExpression() == null ? null : Expressions.staticType(returns.get(0).getReturnedExpression());
		}
		return null;
	}

	private static boolean isNested(CtElement element, CtElement root) {
		CtElement current = element;
		while (current != root && current.isParentInitialized()) {
			current = current.getParent();
			if (current == root) {
				return false;
			}
			if (current instanceof CtLambda || current instanceof CtType) {
				return true;
			}
		}
		return false;
	}

	private static boolean isCaughtWithin(CtElement source, CtElement root, CtTypeReference<?> exception) {
		return handlers(source, root).stream().flatMap(List::stream).anyMatch(caught -> isSubtype(exception, caught));
	}

	private static boolean isChecked(CtTypeReference<?> type) {
		return TypeUnifier.isSubtype(type, THROWABLE)
				&& !TypeUnifier.isSubtype(type, RUNTIME_EXCEPTION)
				&& !TypeUnifier.isSubtype(type, ERROR);
	}

	private static boolean isHandled(CtElement location, CtTypeReference<?> exception) {
		if (isCaughtWithin(location, null, exception)) {
			return true;
		}
		CtElement boundary = location.getParent(CheckedExceptions::isBoundary);
		return boundary instanceof CtExecutable && !(boundary instanceof CtLambda)
				&& ((CtExecutable<?>) boundary).getThrownTypes().stream().anyMatch(declared -> isSubtype(exception, declared));
	}

	private static boolean hasSpecificHandler(List<CtElement> matched, CtTypeReference<?> exception) {
		for (List<CtTypeReference<?>> caught : handlers(matched.get(0), null)) {
			if (caught.stream().anyMatch(type -> isSubtype(type, exception))) {
				return true;
			}
			if (caught.stream().anyMatch(type -> isSubtype(exception, type))) {
				return false;
			}
		}
		return false;
	}

	private static List<List<CtTypeReference<?>>> handlers(CtElement from, CtElement stop) {
		List<List<CtTypeReference<?>>> result = new ArrayList<>();
		CtElement current = from;
		while (current != stop && current.isParentInitialized()) {
			CtElement parent = current.getParent();
			if (parent instanceof CtTry && isGuarded(current)) {
				result.add(caughtTypes((CtTry) parent));
			}
			if (isBoundary(parent)) {
				break;
			}
			current = parent;
		}
		return result;
	}

	private static boolean isBoundary(CtElement element) {
		return element instanceof CtExecutable || element instanceof CtType;
	}

	private static boolean isGuarded(CtElement child) {
		CtRole role = child.getRoleInParent();
		return role == CtRole.BODY || role == CtRole.TRY_RESOURCE;
	}

	private static List<CtTypeReference<?>> caughtTypes(CtTry tryStatement) {
		List<CtTypeReference<?>> result = new ArrayList<>();
		for (CtCatch catcher : tryStatement.getCatchers()) {
			CtCatchVariable<?> parameter = catcher.getParameter();
			if (parameter.getMultiTypes().isEmpty()) {
				result.add(parameter.getType());
			} else {
				result.addAll(parameter.getMultiTypes());
			}
		}
		return result;
	}

	private static boolean isSubtype(CtTypeReference<?> type, CtTypeReference<?> supertype) {
		return type != null && supertype != null && TypeUnifier.isSubtype(type, TypeUnifier.erasureName(supertype));
	}
}
