/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import spoon.processing.AbstractProcessor;
import spoon.reflect.declaration.CtType;
import spoon.support.Experimental;

/**
 * A processor applying rewrite rules to every top level type of the model in one traversal per type.
 */
@Experimental
public final class RewriteProcessor extends AbstractProcessor<CtType<?>> {
	private final RewriteRules rules;
	private final RewriteRules.Strategy strategy;
	private final List<Rewrite> rewrites = new ArrayList<>();

	/**
	 * @param rules the rules to apply with {@link RewriteRules.Strategy#INNERMOST_FIRST}, at each element the first matching rule wins
	 */
	public RewriteProcessor(List<RewriteRule> rules) {
		this(rules, RewriteRules.Strategy.INNERMOST_FIRST);
	}

	/**
	 * @param rules the rules to apply
	 * @param strategy how overlapping matches are chosen
	 */
	public RewriteProcessor(List<RewriteRule> rules, RewriteRules.Strategy strategy) {
		this.rules = RewriteRules.of(rules);
		this.strategy = strategy;
	}

	@Override
	public boolean isToBeProcessed(CtType<?> candidate) {
		return candidate.isTopLevel();
	}

	@Override
	public void process(CtType<?> type) {
		rewrites.addAll(rules.apply(type, strategy));
	}

	/**
	 * @return all rewrites done so far, in the order they were applied
	 */
	public List<Rewrite> getRewrites() {
		return Collections.unmodifiableList(rewrites);
	}
}
