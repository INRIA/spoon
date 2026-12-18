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
 * Marks an abstract method of a template class as a placeholder. In a before template, a call of the placeholder
 * matches any expression that uses the values matched by its arguments; in the after template, the call is
 * replaced by that expression, with those values replaced by the arguments of the call in the after template.
 * By default every argument must be used, see {@link MayOptionallyUse}.
 */
@Experimental
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.METHOD)
public @interface Placeholder {
	/**
	 * @return true if the placeholder may match one of its arguments itself, such as {@code x -> x}
	 */
	boolean allowsIdentity() default false;
}
