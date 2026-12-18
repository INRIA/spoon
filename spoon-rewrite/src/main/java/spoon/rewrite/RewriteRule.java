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
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import spoon.Launcher;
import spoon.SpoonException;
import spoon.reflect.code.CtExpression;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtType;
import spoon.support.Experimental;

/**
 * A rule rewriting every match of one of its before templates into its after template.
 *
 * <p>A rule is read from a template class: methods annotated with {@link BeforeTemplate} are alternatives
 * to be matched, the optional method annotated with {@link AfterTemplate} describes the replacement. A rule without after template can only find matches.
 * If any template body is not a single {@code return} statement, all templates of the rule are read as
 * statements templates. With {@link AlsoNegation} on the after template, the negations of the before templates
 * are rewritten into the negation of the after template as well.
 */
@Experimental
public final class RewriteRule {
	private static final Set<String> BEFORE_ANNOTATIONS = Set.of(BeforeTemplate.class.getName());
	private static final Set<String> AFTER_ANNOTATIONS = Set.of(AfterTemplate.class.getName());
	private static final Set<String> NEGATION_ANNOTATIONS = Set.of(AlsoNegation.class.getName());
	static final Set<String> REPEATED_ANNOTATIONS = Set.of(Repeated.class.getName());

	static final class Branch {
		final List<Template> before;
		final Template after;

		Branch(List<Template> before, Template after) {
			this.before = List.copyOf(before);
			this.after = after;
		}
	}

	private final CtType<?> templateType;
	private final List<Branch> branches;

	private RewriteRule(CtType<?> templateType, List<Branch> branches) {
		this.templateType = templateType;
		this.branches = List.copyOf(branches);
	}

	/**
	 * Reads a rule from a template class.
	 *
	 * @param templateType the template class
	 * @return the rule
	 * @throws SpoonException if the class does not describe a valid rule
	 */
	public static RewriteRule of(CtType<?> templateType) {
		List<CtMethod<?>> beforeMethods = new ArrayList<>();
		List<CtMethod<?>> afterMethods = new ArrayList<>();
		for (CtMethod<?> method : templateType.getMethods()) {
			if (hasAnnotation(method, BEFORE_ANNOTATIONS)) {
				beforeMethods.add(method);
			} else if (hasAnnotation(method, AFTER_ANNOTATIONS)) {
				afterMethods.add(method);
			}
		}
		if (beforeMethods.isEmpty()) {
			throw new SpoonException("Template class " + templateType.getQualifiedName() + " has no @BeforeTemplate method");
		}
		if (afterMethods.size() > 1) {
			throw new SpoonException("Template class " + templateType.getQualifiedName() + " has more than one @AfterTemplate method");
		}
		boolean statements = beforeMethods.stream().anyMatch(m -> !Template.isExpressionTemplate(m))
				|| afterMethods.stream().anyMatch(m -> !Template.isExpressionTemplate(m));
		List<Template> before = read(beforeMethods, statements);
		before.forEach(Template::checkHolesAreBound);
		before.sort((a, b) -> Integer.compare(position(a), position(b)));
		Template after = afterMethods.isEmpty() ? null : read(afterMethods, statements).get(0);
		checkConsistency(before, after);
		List<Branch> branches = new ArrayList<>();
		branches.add(new Branch(before, after));
		if (after != null && hasAnnotation(after.getTemplateMethod(), NEGATION_ANNOTATIONS)) {
			if (statements) {
				throw new SpoonException("@AlsoNegation needs expression templates, " + templateType.getQualifiedName() + " has statements templates");
			}
			List<Template> negatedBefore = new ArrayList<>();
			for (Template template : before) {
				negatedBefore.add(template.negated());
			}
			branches.add(new Branch(negatedBefore, after.negated()));
		}
		return new RewriteRule(templateType, branches);
	}

	/**
	 * Reads a rule from the source code of a template class.
	 *
	 * @param source the source code of exactly one class
	 * @return the rule
	 */
	public static RewriteRule parse(String source) {
		return of(Launcher.parseClass(source));
	}

	private static List<Template> read(List<CtMethod<?>> methods, boolean statements) {
		List<Template> result = new ArrayList<>(methods.size());
		for (CtMethod<?> method : methods) {
			result.add(statements ? Template.ofStatements(method) : Template.of(method));
		}
		return result;
	}

	static boolean declaresBeforeTemplate(CtType<?> type) {
		return type.getMethods().stream().anyMatch(m -> hasAnnotation(m, BEFORE_ANNOTATIONS));
	}

	static boolean hasAnnotation(CtElement element, Set<String> qualifiedNames) {
		for (CtAnnotation<?> annotation : element.getAnnotations()) {
			if (qualifiedNames.contains(annotation.getAnnotationType().getQualifiedName())) {
				return true;
			}
		}
		return false;
	}

	private static int position(Template template) {
		CtMethod<?> method = template.getTemplateMethod();
		return method.getPosition().isValidPosition() ? method.getPosition().getSourceStart() : 0;
	}

	private static void checkConsistency(List<Template> before, Template after) {
		if (after == null) {
			return;
		}
		if (after.containsAnyOf()) {
			throw new SpoonException("After template " + after + " uses anyOf, which is only allowed in before templates");
		}
		for (Hole hole : after.getHoles()) {
			if (!after.usesHole(hole.getName())) {
				continue;
			}
			for (Template template : before) {
				Optional<Hole> declared = template.getHoles().stream().filter(h -> h.getName().equals(hole.getName())).findFirst();
				if (declared.isEmpty()) {
					throw new SpoonException("After template " + after + " uses hole '" + hole.getName() + "' which before template " + template + " does not declare");
				}
				if (declared.get().isRepeated() != hole.isRepeated()) {
					throw new SpoonException("Hole '" + hole.getName() + "' must be @Repeated in both " + after + " and " + template);
				}
			}
		}
	}

	/**
	 * Returns a copy of this rule where the hole {@code name} of every before template only matches expressions
	 * accepted by {@code condition}.
	 *
	 * @param name the name of a hole declared by at least one before template
	 * @param condition the additional condition
	 * @return the restricted rule, this instance is not modified
	 * @throws SpoonException if no before template declares the hole
	 */
	public RewriteRule where(String name, Predicate<? super CtExpression<?>> condition) {
		List<Branch> restricted = new ArrayList<>();
		boolean found = false;
		for (Branch branch : branches) {
			List<Template> before = new ArrayList<>();
			for (Template template : branch.before) {
				if (template.hasHole(name)) {
					before.add(template.where(name, condition));
					found = true;
				} else {
					before.add(template);
				}
			}
			restricted.add(new Branch(before, branch.after));
		}
		if (!found) {
			throw new SpoonException("No before template of " + getName() + " has a hole '" + name + "'");
		}
		return new RewriteRule(templateType, restricted);
	}

	/**
	 * @return the before templates as declared, without the negations added by {@link AlsoNegation}
	 */
	public List<Template> getBeforeTemplates() {
		return branches.get(0).before;
	}

	public Optional<Template> getAfterTemplate() {
		return Optional.ofNullable(branches.get(0).after);
	}

	/**
	 * Finds all matches of all before templates, including negated ones, below and including {@code root}.
	 *
	 * @param root the root of the searched tree
	 * @return the matches, grouped by before template in declaration order
	 */
	public List<Match> findMatches(CtElement root) {
		List<Match> result = new ArrayList<>();
		for (Branch branch : branches) {
			for (Template template : branch.before) {
				for (Match match : template.findMatches(root)) {
					result.add(match.withRule(this));
				}
			}
		}
		return result;
	}

	/**
	 * Replaces every match below and including {@code root} by the code generated from the after template.
	 * Inner code is rewritten before the code containing it, the generated code is not matched again.
	 * The template class itself is never rewritten, types that call none of the required methods are skipped.
	 *
	 * @param root the root of the rewritten tree
	 * @return the done rewrites in the order they were applied
	 * @throws SpoonException if the rule has no after template
	 */
	public List<Rewrite> apply(CtElement root) {
		if (branches.get(0).after == null) {
			throw new SpoonException("Rule " + getName() + " has no @AfterTemplate method, it can only find matches");
		}
		return new Rewriter(List.of(this)).apply(root);
	}

	/**
	 * @return the qualified name of the template class
	 */
	public String getName() {
		return templateType.getQualifiedName();
	}

	/**
	 * @return the first sentence of the rule class's Javadoc, with inline tags reduced to their text, empty if the
	 * class has no Javadoc or comments were not read into the model
	 */
	public Optional<String> getDescription() {
		String doc = templateType.getDocComment();
		if (doc == null || doc.isBlank()) {
			return Optional.empty();
		}
		String text = INLINE_TAG.matcher(doc).replaceAll("$1").replaceAll("\\s+", " ").trim();
		int end = text.indexOf(". ");
		return Optional.of(end < 0 ? text : text.substring(0, end + 1));
	}

	private static final Pattern INLINE_TAG = Pattern.compile("\\{@(?:link|linkplain|code)\\s+([^}]*)}");

	public CtType<?> getTemplateType() {
		return templateType;
	}

	boolean canRewrite() {
		return branches.get(0).after != null;
	}

	List<Branch> getBranches() {
		return branches;
	}

	@Override
	public String toString() {
		return getName();
	}
}
