/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import spoon.reflect.code.CtExpression;
import spoon.support.Experimental;

/**
 * A condition on the expressions a hole may bind, used by {@link Matches} and {@link NotMatches}.
 * Implementations need a public constructor without parameters.
 */
@Experimental
@FunctionalInterface
public interface HoleMatcher {
	/**
	 * @param expression a candidate value of the hole, without the casts matched by the template
	 * @return true if the hole may bind the expression
	 */
	boolean matches(CtExpression<?> expression);
}
