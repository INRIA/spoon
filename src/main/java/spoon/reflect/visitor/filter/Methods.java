/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor.filter;

import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtMethod;
import spoon.support.Experimental;

import java.util.stream.Stream;

/**
 * Finds methods and lambdas which are related to each other by overriding.
 * <p>
 * All streams are lazy and sequential.
 */
@Experimental
public final class Methods {

	private Methods() {
	}

	/**
	 * Returns all methods of the model which are overridden by the given method.
	 *
	 * @param method the overriding method
	 * @return the overridden methods in scanning order
	 */
	public static Stream<CtMethod<?>> overridden(CtMethod<?> method) {
		OverriddenMethodFilter filter = new OverriddenMethodFilter(method);
		return method.getFactory().Package().getRootPackage().descendants(CtMethod.class)
			.filter(candidate -> filter.matches(candidate))
			.map(candidate -> (CtMethod<?>) candidate);
	}

	/**
	 * Returns all methods and lambdas which have the same signature as the given executable
	 * and are part of the same or a related inheritance hierarchy.
	 * These are the executables which have to change together if the signature changes.
	 *
	 * @param executable a method or a lambda. Other executables have no related executables.
	 * @return the related executables, without the given one
	 */
	public static Stream<CtExecutable<?>> withSameSignature(CtExecutable<?> executable) {
		return new SameSignatureSearch(executable, false, true).stream();
	}
}
