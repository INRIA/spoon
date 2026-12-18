/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.List;

import spoon.SpoonException;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtType;
import spoon.support.Experimental;

/**
 * An ordered collection of {@link RewriteRule}s. A collection can be read from a class whose nested classes are
 * rules, as in Error Prone Support's Refaster rule collections.
 */
@Experimental
public final class RewriteRules {

	/**
	 * How matches that overlap are combined.
	 */
	public enum Strategy {
		/**
		 * Finds all matches in the unchanged model and applies them inner first. An enclosing match is applied too when
		 * the inner rewrites lie inside the values bound to its holes, otherwise it is dropped. Generated code is never
		 * matched again; at each element the first matching rule wins.
		 */
		INNERMOST_FIRST,
		/**
		 * Finds all matches in the unchanged model, then rewrites the largest ones that do not overlap; for the same
		 * code the shortest replacement wins. This is how Refaster rules are applied by Error Prone Support.
		 */
		LARGEST_MATCH
	}

	private final List<RewriteRule> rules;

	private RewriteRules(List<RewriteRule> rules) {
		this.rules = List.copyOf(rules);
	}

	/**
	 * @param rules the rules in the order they are tried
	 * @return the collection
	 */
	public static RewriteRules of(List<RewriteRule> rules) {
		return new RewriteRules(rules);
	}

	/**
	 * Reads every rule declared by {@code type} or by a class nested in it, at any depth.
	 *
	 * @param type the rule class or the class containing rule classes
	 * @return the collection, in declaration order
	 * @throws SpoonException if a rule class is invalid or no rule is found
	 */
	public static RewriteRules of(CtType<?> type) {
		List<RewriteRule> result = new ArrayList<>();
		for (CtType<?> ruleType : ruleTypes(type)) {
			result.add(RewriteRule.of(ruleType));
		}
		if (result.isEmpty()) {
			throw new SpoonException(type.getQualifiedName() + " declares no rule");
		}
		return new RewriteRules(result);
	}

	/**
	 * @param type a class
	 * @return {@code type} and its nested classes, at any depth, that declare at least one before template
	 */
	public static List<CtType<?>> ruleTypes(CtType<?> type) {
		List<CtType<?>> result = new ArrayList<>();
		collect(type, result);
		return result;
	}

	private static void collect(CtType<?> type, List<CtType<?>> result) {
		if (RewriteRule.declaresBeforeTemplate(type)) {
			result.add(type);
		}
		for (CtType<?> nested : type.getNestedTypes()) {
			collect(nested, result);
		}
	}

	public List<RewriteRule> getRules() {
		return rules;
	}

	/**
	 * Applies all rules with {@link Strategy#INNERMOST_FIRST}.
	 *
	 * @param root the root of the rewritten tree
	 * @return the done rewrites, {@link Match#getRule()} names the rule of each
	 */
	public List<Rewrite> apply(CtElement root) {
		return apply(root, Strategy.INNERMOST_FIRST);
	}

	/**
	 * Applies all rules in one pass.
	 *
	 * @param root the root of the rewritten tree
	 * @param strategy how overlapping matches are combined
	 * @return the done rewrites, {@link Match#getRule()} names the rule of each
	 */
	public List<Rewrite> apply(CtElement root, Strategy strategy) {
		Rewriter rewriter = new Rewriter(rules);
		return strategy == Strategy.LARGEST_MATCH ? rewriter.applyLargestMatches(root) : rewriter.apply(root);
	}

	/**
	 * Analyzes code without changing it: reports where the rules apply, with the replacement
	 * {@link Strategy#LARGEST_MATCH} would make, and where rules without after template match.
	 *
	 * @param root the root of the analyzed tree
	 * @return the findings, in source order
	 */
	public List<Finding> analyze(CtElement root) {
		return new Rewriter(rules).analyze(root);
	}

	/**
	 * Finds the matches of all rules without changing the model, rules without after template included.
	 *
	 * @param root the root of the searched tree
	 * @return the matches, {@link Match#getRule()} names the rule of each
	 */
	public List<Match> findMatches(CtElement root) {
		return new Rewriter(rules).findMatches(root);
	}
}
