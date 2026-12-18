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

import spoon.reflect.reference.CtTypeReference;

/**
 * Widening primitive conversions (JLS 5.1.2) and integral types, shared by matching, type unification and negation.
 */
final class PrimitiveTypes {
	private static final List<String> NUMERIC = List.of("byte", "short", "int", "long", "float", "double");
	private static final Set<String> INTEGRAL = Set.of("byte", "short", "char", "int", "long");

	private PrimitiveTypes() {
	}

	static boolean widens(String from, String to) {
		if (from.equals(to)) {
			return true;
		}
		if ("char".equals(from)) {
			return NUMERIC.indexOf(to) >= NUMERIC.indexOf("int");
		}
		int fromIndex = NUMERIC.indexOf(from);
		return fromIndex >= 0 && NUMERIC.indexOf(to) > fromIndex;
	}

	static boolean widensIntegral(CtTypeReference<?> from, CtTypeReference<?> to) {
		return from != null && to != null && INTEGRAL.contains(from.getQualifiedName()) && INTEGRAL.contains(to.getQualifiedName())
				&& widens(from.getQualifiedName(), to.getQualifiedName());
	}

	static boolean isIntegral(CtTypeReference<?> type) {
		return type != null && INTEGRAL.contains(type.unbox().getQualifiedName());
	}
}
