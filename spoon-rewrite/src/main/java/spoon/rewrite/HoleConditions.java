/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import spoon.SpoonException;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtFieldRead;
import spoon.reflect.code.CtTypeAccess;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtParameter;

final class HoleConditions {
	private HoleConditions() {
	}

	static List<Predicate<? super CtExpression<?>>> read(CtMethod<?> method, CtParameter<?> parameter) {
		List<Predicate<? super CtExpression<?>>> result = new ArrayList<>();
		for (CtAnnotation<?> annotation : parameter.getAnnotations()) {
			if (Annotations.is(annotation, Matches.class)) {
				HoleMatcher matcher = instantiate(method, annotation);
				result.add(matcher::matches);
			} else if (Annotations.is(annotation, NotMatches.class)) {
				HoleMatcher matcher = instantiate(method, annotation);
				result.add(expression -> !matcher.matches(expression));
			}
		}
		return result;
	}

	private static HoleMatcher instantiate(CtMethod<?> method, CtAnnotation<?> annotation) {
		CtExpression<?> value = annotation.getValue("value");
		if (!(value instanceof CtFieldRead) || !(((CtFieldRead<?>) value).getTarget() instanceof CtTypeAccess)) {
			throw new SpoonException("The value of " + annotation + " in " + Template.describe(method) + " must be a class literal");
		}
		String className = ((CtTypeAccess<?>) ((CtFieldRead<?>) value).getTarget()).getAccessedType().getQualifiedName();
		try {
			Class<?> matcherClass = load(className, method.getFactory().getEnvironment().getInputClassLoader());
			if (!HoleMatcher.class.isAssignableFrom(matcherClass)) {
				throw new SpoonException(className + " used in " + Template.describe(method) + " does not implement " + HoleMatcher.class.getName());
			}
			return (HoleMatcher) matcherClass.getDeclaredConstructor().newInstance();
		} catch (ReflectiveOperationException | LinkageError e) {
			throw new SpoonException("Cannot instantiate hole matcher " + className + " used in " + Template.describe(method), e);
		}
	}

	private static Class<?> load(String className, ClassLoader loader) throws ClassNotFoundException {
		String name = className;
		while (true) {
			try {
				return Class.forName(name, true, loader);
			} catch (ClassNotFoundException e) {
				int dot = name.lastIndexOf('.');
				if (dot < 0) {
					throw e;
				}
				name = name.substring(0, dot) + '$' + name.substring(dot + 1);
			}
		}
	}
}
