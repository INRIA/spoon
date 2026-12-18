/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import spoon.reflect.code.CtCatch;
import spoon.reflect.code.CtFieldAccess;
import spoon.reflect.code.CtFor;
import spoon.reflect.code.CtForEach;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtStatementList;
import spoon.reflect.code.CtThisAccess;
import spoon.reflect.code.CtTryWithResource;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.visitor.filter.TypeFilter;

/**
 * Checks that local variables a replacement declares in the enclosing statement list neither clash with a variable in
 * scope there, nor with a later declaration, nor capture later uses of an equally named field.
 */
final class DeclarationConflicts {
	private DeclarationConflicts() {
	}

	static boolean free(List<CtElement> matched, List<CtElement> replacement) {
		Set<String> declared = new HashSet<>();
		for (CtElement element : replacement) {
			if (element instanceof CtLocalVariable) {
				declared.add(((CtLocalVariable<?>) element).getSimpleName());
			}
		}
		for (CtElement element : matched) {
			if (element instanceof CtLocalVariable) {
				declared.remove(((CtLocalVariable<?>) element).getSimpleName());
			}
		}
		CtElement first = matched.get(0);
		if (declared.isEmpty() || !(first.getParent() instanceof CtStatementList)) {
			return true;
		}
		List<CtStatement> statements = ((CtStatementList) first.getParent()).getStatements();
		int end = statements.indexOf(matched.get(matched.size() - 1));
		for (String name : declared) {
			if (isVisible(first, name)) {
				return false;
			}
			for (CtStatement following : statements.subList(end + 1, statements.size())) {
				if (declares(following, name) || usesField(following, name)) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean isVisible(CtElement element, String name) {
		CtElement current = element;
		while (current.isParentInitialized() && !(current.getParent() instanceof CtType)) {
			CtElement parent = current.getParent();
			if (parent instanceof CtStatementList) {
				for (CtStatement statement : ((CtStatementList) parent).getStatements()) {
					if (statement == current) {
						break;
					}
					if (statement instanceof CtLocalVariable && name.equals(((CtLocalVariable<?>) statement).getSimpleName())
							|| declaresPatternVariable(statement, name)) {
						return true;
					}
				}
			}
			if (parent instanceof CtFor && ((CtFor) parent).getForInit().stream().anyMatch(init -> hasName(init, name))
					|| parent instanceof CtForEach && hasName(((CtForEach) parent).getVariable(), name)
					|| parent instanceof CtCatch && hasName(((CtCatch) parent).getParameter(), name)
					|| parent instanceof CtTryWithResource && ((CtTryWithResource) parent).getResources().stream().anyMatch(resource -> hasName(resource, name))
					|| parent instanceof CtExecutable && ((CtExecutable<?>) parent).getParameters().stream().anyMatch(parameter -> hasName(parameter, name))) {
				return true;
			}
			current = parent;
		}
		return false;
	}

	private static boolean declaresPatternVariable(CtStatement statement, String name) {
		return statement.getElements(new TypeFilter<>(CtLocalVariable.class)).stream()
				.anyMatch(variable -> !(variable.getParent() instanceof CtStatementList) && variable.getRoleInParent() == spoon.reflect.path.CtRole.VARIABLE
						&& name.equals(variable.getSimpleName()));
	}

	private static boolean declares(CtElement element, String name) {
		return element.getElements(new TypeFilter<>(CtVariable.class)).stream().anyMatch(variable -> !(variable instanceof CtField) && name.equals(variable.getSimpleName()));
	}

	private static boolean usesField(CtElement element, String name) {
		for (CtFieldAccess<?> access : element.getElements(new TypeFilter<>(CtFieldAccess.class))) {
			if (name.equals(access.getVariable().getSimpleName()) && (access.getTarget() == null || access.getTarget().isImplicit() && access.getTarget() instanceof CtThisAccess)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasName(CtElement element, String name) {
		return element instanceof CtVariable && name.equals(((CtVariable<?>) element).getSimpleName());
	}
}
