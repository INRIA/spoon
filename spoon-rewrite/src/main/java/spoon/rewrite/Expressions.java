/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.List;

import spoon.reflect.code.CtAnnotationFieldAccess;
import spoon.reflect.code.CtArrayWrite;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtSuperAccess;
import spoon.reflect.code.CtTypeAccess;
import spoon.reflect.code.CtVariableWrite;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.reference.CtTypeReference;

final class Expressions {
	private Expressions() {
	}

	static CtTypeReference<?> staticType(CtExpression<?> expression) {
		List<CtTypeReference<?>> casts = expression.getTypeCasts();
		if (!casts.isEmpty()) {
			return casts.get(0);
		}
		CtTypeReference<?> type = expression.getType();
		if (isUnresolved(type) && expression.getParent() instanceof CtInvocation && ((CtInvocation<?>) expression.getParent()).getTarget() == expression) {
			CtTypeReference<?> declaring = ((CtInvocation<?>) expression.getParent()).getExecutable().getDeclaringType();
			return declaring == null ? type : declaring;
		}
		return type;
	}

	private static boolean isUnresolved(CtTypeReference<?> type) {
		return type == null || "?".equals(type.getSimpleName());
	}

	static boolean isValue(CtElement candidate) {
		return candidate instanceof CtExpression
				&& !(candidate instanceof CtTypeAccess
				|| candidate instanceof CtSuperAccess
				|| candidate instanceof CtAnnotation
				|| candidate instanceof CtAnnotationFieldAccess
				|| candidate instanceof CtVariableWrite
				|| candidate instanceof CtArrayWrite);
	}
}
