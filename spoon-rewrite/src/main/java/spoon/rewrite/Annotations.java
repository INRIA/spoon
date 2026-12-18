/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.lang.annotation.Annotation;

import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtElement;

final class Annotations {
	private Annotations() {
	}

	static CtAnnotation<?> find(CtElement element, Class<? extends Annotation> type) {
		for (CtAnnotation<?> annotation : element.getAnnotations()) {
			if (is(annotation, type)) {
				return annotation;
			}
		}
		return null;
	}

	static boolean has(CtElement element, Class<? extends Annotation> type) {
		return find(element, type) != null;
	}

	static boolean is(CtAnnotation<?> annotation, Class<? extends Annotation> type) {
		return type.getName().equals(annotation.getAnnotationType().getQualifiedName());
	}

	static boolean flag(CtAnnotation<?> annotation, String key, boolean defaultValue) {
		CtExpression<?> value = annotation.getValues().get(key);
		return value instanceof CtLiteral && ((CtLiteral<?>) value).getValue() instanceof Boolean ? (Boolean) ((CtLiteral<?>) value).getValue() : defaultValue;
	}
}
