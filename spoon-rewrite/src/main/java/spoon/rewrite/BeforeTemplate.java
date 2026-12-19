/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import spoon.support.Experimental;

/**
 * Marks a template method describing code to be matched. A rule may have several before templates,
 * they are alternatives.
 */
@Experimental
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.METHOD)
public @interface BeforeTemplate {

	/**
	 * @return whether an {@code if} statement or conditional expression of this template also matches code with the
	 *         negated condition and swapped branches. Switch it off for rules about the form of the condition itself.
	 */
	boolean matchSwappedBranches() default true;
}
