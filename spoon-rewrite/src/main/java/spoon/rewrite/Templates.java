/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import spoon.support.Experimental;

/**
 * Helpers that can be used in the code of templates. They are never executed.
 */
@Experimental
public final class Templates {
	private Templates() {
	}

	/**
	 * In a before template, matches code that matches any of the alternatives, the first matching alternative wins.
	 *
	 * @param alternatives the alternative patterns
	 * @param <T> the type of the alternatives
	 * @return never returns
	 */
	@SafeVarargs
	public static <T> T anyOf(T... alternatives) {
		throw new UnsupportedOperationException("Templates.anyOf can only be used in templates");
	}

	/**
	 * Used as the last argument of a varargs call: matches any number of arguments, or a single array.
	 *
	 * @param values the repeated hole holding the arguments
	 * @param <T> the type of the arguments
	 * @return never returns
	 */
	public static <T> T[] asVarargs(T values) {
		throw new UnsupportedOperationException("Templates.asVarargs can only be used in templates");
	}

	/**
	 * As a statement of an after template, generates a comment containing {@code comment}.
	 *
	 * @param comment the text of the comment
	 */
	public static void emitComment(String comment) {
		throw new UnsupportedOperationException("Templates.emitComment can only be used in templates");
	}

	/**
	 * In an after template, generates {@code expression} preceded by a block comment containing {@code comment}.
	 *
	 * @param comment the text of the comment
	 * @param expression the generated expression
	 * @param <T> the type of the expression
	 * @return never returns
	 */
	public static <T> T emitCommentBefore(String comment, T expression) {
		throw new UnsupportedOperationException("Templates.emitCommentBefore can only be used in templates");
	}

	/**
	 * In a before template, matches {@code value instanceof X} and binds the type variable {@code T} to {@code X}.
	 *
	 * @param value the tested value
	 * @param <T> the tested type
	 * @return never returns
	 */
	public static <T> boolean isInstance(Object value) {
		throw new UnsupportedOperationException("Templates.isInstance can only be used in templates");
	}

	/**
	 * In a template, stands for the class literal {@code X.class} of the type bound to {@code T}.
	 *
	 * @param <T> the type
	 * @return never returns
	 */
	public static <T> Class<T> clazz() {
		throw new UnsupportedOperationException("Templates.clazz can only be used in templates");
	}
}
