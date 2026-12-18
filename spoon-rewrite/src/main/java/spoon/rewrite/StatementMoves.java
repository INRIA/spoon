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
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import spoon.reflect.code.CtAbstractSwitch;
import spoon.reflect.code.CtBreak;
import spoon.reflect.code.CtCFlowBreak;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLabelledFlowBreak;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.code.CtLoop;
import spoon.reflect.code.CtReturn;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtSwitch;
import spoon.reflect.code.CtSwitchExpression;
import spoon.reflect.code.CtTry;
import spoon.reflect.code.CtVariableAccess;
import spoon.reflect.code.CtYieldStatement;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtType;
import spoon.reflect.visitor.filter.TypeFilter;

/**
 * Checks that statements bound to a statement placeholder keep their meaning where the after template puts them:
 * jumps leaving the statements must keep their target, declarations used after the match must stay visible.
 */
final class StatementMoves {
	private StatementMoves() {
	}

	static boolean preserved(Match match, Template after) {
		Template before = match.getTemplate();
		for (Map.Entry<CtInvocation<?>, PlaceholderMethod> call : before.getPlaceholderCalls().entrySet()) {
			Bindings.PlaceholderValue value = match.getBindings().getPlaceholder(call.getValue().getName());
			if (value == null || !value.isStatements()) {
				continue;
			}
			List<CtInvocation<?>> moved = new ArrayList<>();
			for (Map.Entry<CtInvocation<?>, PlaceholderMethod> afterCall : after.getPlaceholderCalls().entrySet()) {
				if (afterCall.getValue().getName().equals(call.getValue().getName())) {
					moved.add(afterCall.getKey());
				}
			}
			List<String> context = jumpContext(call.getKey(), before.getTemplateMethod());
			boolean changesContext = moved.stream().anyMatch(target -> !jumpContext(target, after.getTemplateMethod()).equals(context));
			if (changesContext && hasEscapingJump(value.statements())) {
				return false;
			}
			boolean narrows = isTopLevel(call.getKey(), before.getTemplateMethod())
					&& moved.stream().anyMatch(target -> !isTopLevel(target, after.getTemplateMethod()));
			if (narrows && declarationUsedAfter(value.statements())) {
				return false;
			}
		}
		return true;
	}

	private static List<String> jumpContext(CtElement call, CtMethod<?> method) {
		List<String> result = new ArrayList<>();
		for (CtElement current = call.getParent(); current != null && current != method; current = current.getParent()) {
			if (current instanceof CtLoop || current instanceof CtAbstractSwitch || current instanceof CtExecutable || current instanceof CtTry) {
				result.add(current.getClass().getSimpleName());
			}
		}
		return result;
	}

	private static boolean isTopLevel(CtElement call, CtMethod<?> method) {
		return call.getParent() == method.getBody();
	}

	private static boolean hasEscapingJump(List<CtElement> statements) {
		for (CtElement statement : statements) {
			for (CtCFlowBreak jump : statement.getElements(new TypeFilter<>(CtCFlowBreak.class))) {
				CtElement target = target(jump);
				if (target == null || !Rewriter.isInsideAny(target, statements)) {
					return true;
				}
			}
		}
		return false;
	}

	private static CtElement target(CtCFlowBreak jump) {
		if (jump instanceof CtReturn) {
			return jump.getParent(CtExecutable.class);
		}
		if (jump instanceof CtYieldStatement) {
			return jump.getParent(CtSwitchExpression.class);
		}
		if (!(jump instanceof CtLabelledFlowBreak)) {
			return null;
		}
		String label = ((CtLabelledFlowBreak) jump).getTargetLabel();
		for (CtElement current = jump.getParent(); current != null && !(current instanceof CtExecutable) && !(current instanceof CtType); current = current.getParent()) {
			if (label != null ? current instanceof CtStatement && label.equals(((CtStatement) current).getLabel())
					: current instanceof CtLoop || jump instanceof CtBreak && current instanceof CtSwitch) {
				return current;
			}
		}
		return null;
	}

	private static boolean declarationUsedAfter(List<CtElement> statements) {
		CtElement first = statements.isEmpty() ? null : statements.get(0);
		CtElement scope = first == null || !first.isParentInitialized() ? null : first.getParent();
		if (scope == null) {
			return false;
		}
		Set<String> names = new HashSet<>();
		Set<CtElement> declarations = Collections.newSetFromMap(new IdentityHashMap<>());
		for (CtElement statement : statements) {
			if (statement instanceof CtLocalVariable) {
				names.add(((CtLocalVariable<?>) statement).getSimpleName());
				declarations.add(statement);
			}
		}
		if (declarations.isEmpty()) {
			return false;
		}
		for (CtVariableAccess<?> access : scope.getElements(new TypeFilter<>(CtVariableAccess.class))) {
			if (access.getVariable() != null && names.contains(access.getVariable().getSimpleName())
					&& declarations.contains(access.getVariable().getDeclaration()) && !Rewriter.isInsideAny(access, statements)) {
				return true;
			}
		}
		return false;
	}

}
