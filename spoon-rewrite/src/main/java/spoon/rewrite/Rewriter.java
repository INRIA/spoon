/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import spoon.reflect.code.CtAbstractInvocation;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtStatementList;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.reference.CtFieldReference;
import spoon.reflect.reference.CtReference;
import spoon.reflect.reference.CtVariableReference;
import spoon.reflect.visitor.filter.TypeFilter;

final class Rewriter {
	private static final class Candidate {
		private final RewriteRule rule;
		private final Template after;
		private final List<Template> before;

		Candidate(RewriteRule rule, Template after, List<Template> before) {
			this.rule = rule;
			this.after = after;
			this.before = before;
		}
	}

	private final List<RewriteRule> rules;
	private final Set<CtType<?>> templateTypes = Collections.newSetFromMap(new IdentityHashMap<>());

	Rewriter(List<RewriteRule> rules) {
		this.rules = rules;
		for (RewriteRule rule : rules) {
			templateTypes.add(rule.getTemplateType());
		}
	}

	List<Rewrite> apply(CtElement root) {
		return apply(collect(root));
	}

	List<Rewrite> applyLargestMatches(CtElement root) {
		return apply(largest(collect(root)));
	}

	List<Finding> analyze(CtElement root) {
		List<Finding> findings = new ArrayList<>();
		Set<CtElement> found = Collections.newSetFromMap(new IdentityHashMap<>());
		for (Planned chosen : largest(collect(root))) {
			findings.add(new Finding(chosen.match, chosen.preview));
			found.addAll(chosen.match.getMatchedElements());
		}
		List<RewriteRule> checkOnly = new ArrayList<>();
		for (RewriteRule rule : rules) {
			if (!rule.canRewrite()) {
				checkOnly.add(rule);
			}
		}
		for (Match match : findMatches(root, checkOnly)) {
			if (found.add(match.getMatchedElements().get(0))) {
				findings.add(new Finding(match, null));
			}
		}
		findings.sort(Finding.SOURCE_ORDER);
		return findings;
	}

	private List<Rewrite> apply(List<Planned> planned) {
		Map<CtElement, CtElement> replaced = new IdentityHashMap<>();
		List<CtElement> applied = new ArrayList<>();
		List<Rewrite> rewrites = new ArrayList<>();
		for (Planned candidate : planned) {
			Match match = candidate.match;
			if (!isIndependent(match, applied)) {
				continue;
			}
			Bindings bindings = match.getBindings().mapValues(value -> replaced.getOrDefault(value, value));
			List<CtElement> matched = match.getMatchedElements();
			Optional<List<CtElement>> replacement = generate(candidate.after, match, bindings);
			if (replacement.isEmpty()) {
				continue;
			}
			if (match.getTemplate().getKind() == Template.Kind.EXPRESSION) {
				matched.get(0).replace(replacement.get().get(0));
				replaced.put(matched.get(0), replacement.get().get(0));
			} else {
				matched.get(0).replace(replacement.get());
				for (int j = 1; j < matched.size(); j++) {
					matched.get(j).delete();
				}
			}
			applied.addAll(matched);
			rewrites.add(new Rewrite(match, replacement.get()));
		}
		return rewrites;
	}

	private static Optional<List<CtElement>> generate(Template after, Match match, Bindings bindings) {
		List<CtElement> matched = match.getMatchedElements();
		if (!after.bindsTypeVariables(bindings)) {
			return Optional.empty();
		}
		List<CtElement> replacement = after.generate(matched.get(0).getFactory(), freshNames(after, matched, bindings));
		if (!CheckedExceptions.preserved(matched, replacement) || !DeclarationConflicts.free(matched, replacement) || !StatementMoves.preserved(match, after)) {
			return Optional.empty();
		}
		return Optional.of(replacement);
	}

	private static boolean isIndependent(Match match, List<CtElement> applied) {
		List<CtElement> values = match.getBindings().getValueElements();
		List<CtElement> placeholders = match.getBindings().getPlaceholderElements();
		for (CtElement earlier : applied) {
			for (CtElement matched : match.getMatchedElements()) {
				if (earlier == matched || matched.hasParent(earlier)) {
					return false;
				}
				if (earlier.hasParent(matched)) {
					if (isInsideAny(earlier, placeholders) || !isInsideAny(earlier, values)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	static boolean isInsideAny(CtElement element, Collection<? extends CtElement> containers) {
		for (CtElement container : containers) {
			if (element == container || element.hasParent(container)) {
				return true;
			}
		}
		return false;
	}

	private static final class Planned {
		private final Match match;
		private final Template after;
		private final List<CtElement> preview;
		private final int size;
		private final int replacementSize;

		Planned(Match match, Template after, List<CtElement> preview) {
			this.match = match;
			this.after = after;
			this.preview = preview;
			this.size = count(match.getMatchedElements());
			this.replacementSize = count(preview);
		}

		private static int count(List<CtElement> elements) {
			int count = 0;
			for (CtElement element : elements) {
				count += element.getElements(new TypeFilter<>(CtElement.class)).size();
			}
			return count;
		}
	}

	private List<Planned> collect(CtElement root) {
		List<Planned> planned = new ArrayList<>();
		collect(root, candidates(root), planned);
		return planned;
	}

	private void collect(CtElement element, List<Candidate> active, List<Planned> planned) {
		if (active.isEmpty() || templateTypes.contains(element)) {
			return;
		}
		for (CtElement child : element.getDirectChildren()) {
			if (!(child instanceof CtReference)) {
				collect(child, child instanceof CtType ? candidates(child) : active, planned);
			}
		}
		if (element instanceof CtStatementList) {
			List<CtStatement> statements = ((CtStatementList) element).getStatements();
			for (int index = 0; index < statements.size(); index++) {
				List<CtStatement> rest = statements.subList(index, statements.size());
				plan(active, Template.Kind.STATEMENTS, template -> template.matchPrefix(rest), planned);
			}
		}
		if (element instanceof CtExpression && element.isParentInitialized()) {
			plan(active, Template.Kind.EXPRESSION, template -> template.match(List.of(element)), planned);
		}
	}

	private static void plan(List<Candidate> candidates, Template.Kind kind, Function<Template, Optional<Match>> matcher, List<Planned> planned) {
		for (Candidate candidate : candidates) {
			Template after = candidate.after;
			if (after.getKind() != kind) {
				continue;
			}
			for (Template template : candidate.before) {
				Optional<Match> match = matcher.apply(template);
				Optional<List<CtElement>> preview = match.flatMap(found -> generate(after, found, found.getBindings()));
				if (preview.isPresent()) {
					planned.add(new Planned(match.get().withRule(candidate.rule), after, preview.get()));
					break;
				}
			}
		}
	}

	private static List<Planned> largest(List<Planned> planned) {
		List<Planned> sorted = new ArrayList<>(planned);
		sorted.sort(Comparator.comparingInt((Planned candidate) -> candidate.size).reversed().thenComparingInt(candidate -> candidate.replacementSize));
		Set<CtElement> covered = Collections.newSetFromMap(new IdentityHashMap<>());
		List<Planned> selected = new ArrayList<>();
		for (Planned candidate : sorted) {
			if (candidate.match.getMatchedElements().stream().anyMatch(covered::contains)) {
				continue;
			}
			selected.add(candidate);
			for (CtElement element : candidate.match.getMatchedElements()) {
				covered.addAll(element.getElements(new TypeFilter<>(CtElement.class)));
			}
		}
		return selected;
	}

	private static Bindings freshNames(Template after, List<CtElement> matched, Bindings bindings) {
		Set<String> taken = null;
		Bindings result = bindings;
		for (String name : after.getDeclaredLocalNames()) {
			if (bindings.getLocalName(name).isPresent()) {
				continue;
			}
			if (taken == null) {
				taken = namesInScope(matched.get(0));
			}
			String fresh = name;
			for (int i = 2; taken.contains(fresh); i++) {
				fresh = name + i;
			}
			taken.add(fresh);
			result = result.withLocalName(name, fresh);
		}
		return result;
	}

	private static Set<String> namesInScope(CtElement element) {
		CtElement scope = null;
		CtExecutable<?> executable = element.getParent(CtExecutable.class);
		while (executable != null) {
			scope = executable;
			executable = executable.getParent(CtExecutable.class);
		}
		Set<String> names = new HashSet<>();
		for (CtType<?> type = element.getParent(CtType.class); type != null; type = type.getParent(CtType.class)) {
			for (CtFieldReference<?> field : type.getAllFields()) {
				names.add(field.getSimpleName());
			}
			if (scope == null) {
				scope = type;
			}
		}
		if (scope == null) {
			return names;
		}
		for (CtVariable<?> variable : scope.getElements(new TypeFilter<>(CtVariable.class))) {
			names.add(variable.getSimpleName());
		}
		for (CtVariableReference<?> reference : scope.getElements(new TypeFilter<>(CtVariableReference.class))) {
			names.add(reference.getSimpleName());
		}
		return names;
	}

	List<Match> findMatches(CtElement root) {
		return findMatches(root, rules);
	}

	private List<Match> findMatches(CtElement root, List<RewriteRule> selected) {
		List<Match> result = new ArrayList<>();
		for (RewriteRule rule : selected) {
			for (Match match : rule.findMatches(root)) {
				if (!isInsideAny(match.getMatchedElements().get(0), templateTypes)) {
					result.add(match);
				}
			}
		}
		return result;
	}

	private List<Candidate> candidates(CtElement scope) {
		Set<String> called = new HashSet<>();
		for (CtAbstractInvocation<?> invocation : scope.getElements(new TypeFilter<>(CtAbstractInvocation.class))) {
			CtExecutableReference<?> executable = invocation.getExecutable();
			if (executable != null) {
				called.add(executable.getSimpleName());
			}
		}
		List<Candidate> result = new ArrayList<>();
		for (RewriteRule rule : rules) {
			if (!rule.canRewrite()) {
				continue;
			}
			for (RewriteRule.Branch branch : rule.getBranches()) {
				List<Template> before = new ArrayList<>();
				for (Template template : branch.before) {
					if (called.containsAll(template.getRequiredExecutableNames())) {
						before.add(template);
					}
				}
				if (!before.isEmpty()) {
					result.add(new Candidate(rule, branch.after, before));
				}
			}
		}
		return result;
	}
}
