/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtElement;
import spoon.support.Experimental;

/**
 * A place where a rule applies, found without changing the model. The suggested replacement is detached from the
 * model; {@link RewriteRules#apply(CtElement, RewriteRules.Strategy)} applies the same replacements.
 */
@Experimental
public final class Finding {
	static final Comparator<Finding> SOURCE_ORDER = Comparator
			.comparing((Finding finding) -> hasFile(finding.getPosition()) ? finding.getPosition().getFile().getPath() : "")
			.thenComparingInt(finding -> hasFile(finding.getPosition()) ? finding.getPosition().getSourceStart() : -1);

	private final Match match;
	private final List<CtElement> replacement;

	Finding(Match match, List<CtElement> replacement) {
		this.match = match;
		this.replacement = replacement == null ? null : List.copyOf(replacement);
	}

	private static boolean hasFile(SourcePosition position) {
		return position.isValidPosition() && position.getFile() != null;
	}

	public RewriteRule getRule() {
		return match.getRule().orElseThrow();
	}

	public Match getMatch() {
		return match;
	}

	/**
	 * @return the matched expression, or the matched consecutive statements
	 */
	public List<CtElement> getMatchedElements() {
		return match.getMatchedElements();
	}

	/**
	 * @return the position of the first matched element, {@link SourcePosition#NOPOSITION} for generated code
	 */
	public SourcePosition getPosition() {
		return getMatchedElements().get(0).getPosition();
	}

	/**
	 * @return the first sentence of the rule's documentation, or the rule name
	 */
	public String getMessage() {
		return getRule().getDescription().orElse(getRule().getName());
	}

	/**
	 * @return the code that would replace the matched code, empty for a rule without after template
	 */
	public Optional<List<CtElement>> getReplacement() {
		return Optional.ofNullable(replacement);
	}

	/**
	 * @return the replacement printed, empty for a rule without after template
	 */
	public Optional<String> getReplacementText() {
		return getReplacement().map(elements -> elements.stream().map(CtElement::toString).collect(Collectors.joining("\n")));
	}

	@Override
	public String toString() {
		SourcePosition position = getPosition();
		String location = hasFile(position) ? position.getFile().getName() + ":" + position.getLine() + ": " : "";
		String code = getMatchedElements().stream().map(CtElement::toString).collect(Collectors.joining("\n"));
		return location + "[" + getRule().getName() + "] " + getMessage() + ": " + code + getReplacementText().map(text -> " -> " + text).orElse("");
	}
}
