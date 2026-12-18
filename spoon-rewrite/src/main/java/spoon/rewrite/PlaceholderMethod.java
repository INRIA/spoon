/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.List;
import java.util.Set;

import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.reference.CtTypeReference;

final class PlaceholderMethod {
	private static final Set<String> PLACEHOLDER = Set.of(Placeholder.class.getName());
	private static final Set<String> OPTIONAL = Set.of(MayOptionallyUse.class.getName());

	private final CtMethod<?> method;
	private final boolean allowsIdentity;
	private final boolean[] optional;

	private PlaceholderMethod(CtMethod<?> method, boolean allowsIdentity, boolean[] optional) {
		this.method = method;
		this.allowsIdentity = allowsIdentity;
		this.optional = optional;
	}

	static PlaceholderMethod read(CtMethod<?> method) {
		for (CtAnnotation<?> annotation : method.getAnnotations()) {
			if (PLACEHOLDER.contains(annotation.getAnnotationType().getQualifiedName())) {
				CtExpression<?> value = annotation.getValues().get("allowsIdentity");
				boolean identity = value instanceof CtLiteral && Boolean.TRUE.equals(((CtLiteral<?>) value).getValue());
				List<CtParameter<?>> parameters = method.getParameters();
				boolean[] optional = new boolean[parameters.size()];
				for (int i = 0; i < optional.length; i++) {
					optional[i] = RewriteRule.hasAnnotation(parameters.get(i), OPTIONAL);
				}
				return new PlaceholderMethod(method, identity, optional);
			}
		}
		return null;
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
