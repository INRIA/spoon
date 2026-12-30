/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.List;
import java.util.Optional;

import spoon.reflect.declaration.CtElement;
import spoon.support.Experimental;

/**
 * A match of a {@link Template} in a model: the matched elements and the values bound to the holes.
 */
@Experimental
public final class Match {
	private final Template template;
	private final List<CtElement> matchedElements;
	private final Bindings bindings;
	private final RewriteRule rule;

	Match(Template template, List<CtElement> matchedElements, Bindings bindings) {
		this(template, matchedElements, bindings, null);
	}

	private Match(Template template, List<CtElement> matchedElements, Bindings bindings, RewriteRule rule) {
		this.template = template;
		this.matchedElements = List.copyOf(matchedElements);
		this.bindings = bindings;
		this.rule = rule;
	}

	Match withRule(RewriteRule matchingRule) {
		return new Match(template, matchedElements, bindings, matchingRule);
	}

	/**
	 * @return the rule whose before template matched, empty for a match of a template used on its own
	 */
	public Optional<RewriteRule> getRule() {
		return Optional.ofNullable(rule);
	}

	public Template getTemplate() {
		return template;
	}

	/**
	 * @return the matched expression, or the matched consecutive statements
	 */
	public List<CtElement> getMatchedElements() {
		return matchedElements;
	}

	public Bindings getBindings() {
		return bindings;
	}

	@Override
	public String toString() {
		return matchedElements + " with " + bindings;
	}
}
