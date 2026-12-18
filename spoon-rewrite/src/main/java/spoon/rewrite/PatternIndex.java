/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import spoon.reflect.code.CtInvocation;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.reference.CtVariableReference;

/**
 * What the elements of a template pattern stand for: hole occurrences, template local variables and their references,
 * placeholder calls and repeated groups. Built once per template method and shared by its restricted copies.
 */
final class PatternIndex {
	static final PatternIndex EMPTY = new PatternIndex(Collections.emptyMap(), Collections.emptySet(), Collections.emptyMap(), Collections.emptyMap(),
			Collections.emptyMap(), Collections.emptySet(), new TypeUnifier(Collections.emptySet()), false);

	final Map<CtElement, Hole> occurrences;
	final Set<CtVariable<?>> localDeclarations;
	final Map<CtVariableReference<?>, CtVariable<?>> localReferences;
	final Map<CtInvocation<?>, PlaceholderMethod> placeholderCalls;
	final Map<CtElement, List<Hole>> groups;
	final Set<CtElement> groupOccurrences;
	final TypeUnifier unifier;
	final boolean swappedBranches;

	PatternIndex(Map<CtElement, Hole> occurrences, Set<CtVariable<?>> localDeclarations, Map<CtVariableReference<?>, CtVariable<?>> localReferences,
			Map<CtInvocation<?>, PlaceholderMethod> placeholderCalls, Map<CtElement, List<Hole>> groups, Set<CtElement> groupOccurrences,
			TypeUnifier unifier, boolean swappedBranches) {
		this.occurrences = occurrences;
		this.localDeclarations = localDeclarations;
		this.localReferences = localReferences;
		this.placeholderCalls = placeholderCalls;
		this.groups = groups;
		this.groupOccurrences = groupOccurrences;
		this.unifier = unifier;
		this.swappedBranches = swappedBranches;
	}
}
