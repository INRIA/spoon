/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.List;

import spoon.reflect.declaration.CtElement;
import spoon.support.Experimental;

/**
 * One replacement done by {@link RewriteRule#apply(CtElement)}.
 */
@Experimental
public final class Rewrite {
	private final Match match;
	private final List<CtElement> replacement;

	Rewrite(Match match, List<CtElement> replacement) {
		this.match = match;
		this.replacement = List.copyOf(replacement);
	}

	/**
	 * @return the match whose elements were replaced, they are no longer part of the model
	 */
	public Match getMatch() {
		return match;
	}

	/**
	 * @return the elements inserted into the model instead of the matched elements
	 */
	public List<CtElement> getReplacement() {
		return replacement;
	}
}
