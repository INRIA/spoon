/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.Set;

import spoon.reflect.code.CtInvocation;
import spoon.reflect.reference.CtExecutableReference;

final class TemplateCalls {
	private static final Set<String> TYPES = Set.of(Templates.class.getName());

	private TemplateCalls() {
	}

	static boolean is(Object element, String name) {
		if (!(element instanceof CtInvocation)) {
			return false;
		}
		CtExecutableReference<?> executable = ((CtInvocation<?>) element).getExecutable();
		return executable != null
				&& name.equals(executable.getSimpleName())
				&& executable.getDeclaringType() != null
				&& TYPES.contains(executable.getDeclaringType().getQualifiedName());
	}

	static boolean isAny(Object element) {
		return is(element, "anyOf") || is(element, "asVarargs") || is(element, "emitComment")
				|| is(element, "emitCommentBefore") || is(element, "isInstance") || is(element, "clazz");
	}
}
