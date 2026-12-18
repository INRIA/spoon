/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
/**
 * Template based matching and rewriting of Java code, in the style of Refaster.
 *
 * <p>A template is a method whose parameters are the holes of the template. A body consisting of a single
 * {@code return expression;} describes an expression template, any other body describes a sequence of statements.
 *
 * <pre>{@code
 * class StringIsEmpty {
 *     @BeforeTemplate
 *     boolean lengthIsZero(String s) {
 *         return s.length() == 0;
 *     }
 *
 *     @AfterTemplate
 *     boolean isEmpty(String s) {
 *         return s.isEmpty();
 *     }
 * }
 *
 * RewriteRule.of(templateClass).apply(model.getRootPackage());
 * }</pre>
 */
package spoon.rewrite;
