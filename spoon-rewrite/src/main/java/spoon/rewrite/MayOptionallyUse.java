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
 * Marks a parameter of a {@link Placeholder} method whose value does not have to be used by the matched expression.
 */
@Experimental
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.PARAMETER)
public @interface MayOptionallyUse {
}
