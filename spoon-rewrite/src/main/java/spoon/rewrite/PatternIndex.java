/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.List;
import java.util.Map;
import java.util.Set;

import spoon.reflect.code.CtInvocation;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.reference.CtTypeParameterReference;
import spoon.reflect.reference.CtVariableReference;

/**
 * What the elements of a template pattern stand for: hole occurrences, template local variables and their references,
 * placeholder calls and repeated groups. Built once per template method and shared by its restricted copies.
 */
record PatternIndex(Map<CtElement, Hole> occurrences, Set<CtVariable<?>> localDeclarations, Map<CtVariableReference<?>, CtVariable<?>> localReferences,
		Map<CtInvocation<?>, PlaceholderMethod> placeholderCalls, Set<CtElement> placeholderAncestors, Map<CtElement, List<Hole>> groups,
		Set<CtElement> groupOccurrences, Set<CtTypeParameterReference> typeVariableReferences, TypeUnifier unifier, boolean swappedBranches) {
	static final PatternIndex EMPTY = new PatternIndex(Map.of(), Set.of(), Map.of(), Map.of(), Set.of(), Map.of(), Set.of(), Set.of(), new TypeUnifier(Set.of()), false);
}
