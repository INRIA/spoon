/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import spoon.reflect.code.CtInvocation;
import spoon.reflect.reference.CtExecutableReference;

final class TemplateCalls {
	private TemplateCalls() {
	}

	static boolean isTemplatesCall(Object element) {
		if (!(element instanceof CtInvocation)) {
			return false;
		}
		CtExecutableReference<?> executable = ((CtInvocation<?>) element).getExecutable();
		return executable != null && executable.getDeclaringType() != null
				&& Templates.class.getName().equals(executable.getDeclaringType().getQualifiedName());
	}

	static boolean is(Object element, String name) {
		return isTemplatesCall(element) && name.equals(((CtInvocation<?>) element).getExecutable().getSimpleName());
	}
}
