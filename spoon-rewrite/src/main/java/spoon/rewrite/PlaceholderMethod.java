/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.List;

import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.reference.CtTypeReference;

final class PlaceholderMethod {
	private final CtMethod<?> method;
	private final boolean allowsIdentity;
	private final boolean[] optional;

	private PlaceholderMethod(CtMethod<?> method, boolean allowsIdentity, boolean[] optional) {
		this.method = method;
		this.allowsIdentity = allowsIdentity;
		this.optional = optional;
	}

	static PlaceholderMethod read(CtMethod<?> method) {
		CtAnnotation<?> annotation = Annotations.find(method, Placeholder.class);
		if (annotation == null) {
			return null;
		}
		List<CtParameter<?>> parameters = method.getParameters();
		boolean[] optional = new boolean[parameters.size()];
		for (int i = 0; i < optional.length; i++) {
			optional[i] = Annotations.has(parameters.get(i), MayOptionallyUse.class);
		}
		return new PlaceholderMethod(method, Annotations.flag(annotation, "allowsIdentity", false), optional);
	}

	String getName() {
		return method.getSignature();
	}

	CtTypeReference<?> getReturnType() {
		return method.getType();
	}

	boolean isVoid() {
		return "void".equals(method.getType().getQualifiedName());
	}

	boolean allowsIdentity() {
		return allowsIdentity;
	}

	boolean isOptional(int argument) {
		return argument < optional.length && optional[argument];
	}
}
