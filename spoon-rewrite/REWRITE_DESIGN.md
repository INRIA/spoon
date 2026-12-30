# spoon.rewrite: design

Replacement for `spoon.pattern` and `spoon.template`. Branch `feat/rewrite-engine`.

## Model, taken from Refaster

A rule is a class. `@BeforeTemplate` methods are alternatives to match, one optional `@AfterTemplate` method is the replacement.
The **parameters of a template method are its holes**. A body that is a single `return expr;` describes an expression,
any other body a sequence of statements. If one template of a rule is a statements template, all templates of the rule
are read as statements (so `return condition;` can replace an `if`/`else`).

```java
class StringIsEmpty {
	@BeforeTemplate boolean lengthIsZero(String s) { return s.length() == 0; }
	@BeforeTemplate boolean equalsEmpty(String s) { return s.equals(""); }
	@AfterTemplate  boolean isEmpty(String s) { return s.isEmpty(); }
}

RewriteRule.of(templateClass).apply(model.getRootPackage());
RewriteRule.parse(sourceCode).findMatches(element);
```

Why parameters instead of `$x` placeholders: templates stay valid, compiled, type checked Java that IDEs can refactor;
holes are declared and typed, nothing is guessed from names, substrings or "declared outside the template".

Refaster's annotations are not read. Equivalence is checked against Error Prone Support's rule collections, translated
to the Spoon API for the test run.

## Ad hoc templates, taken from OpenRewrite's JavaTemplate

```java
Template t = Template.parseExpression("java.util.Objects.isNull(s)", Map.of("s", "CharSequence"));
t.findMatches(root);
t.generate(factory, Bindings.empty().with("s", expr));
```

Internally this synthesizes a template method, so both entry points share one engine.

## Public API (all @Experimental)

| Type | Role |
|---|---|
| `RewriteRule` | `of(CtType)`, `parse(String)`, `findMatches(root)`, `apply(root) -> List<Rewrite>` |
| `Template` | `of(CtMethod)`, `parseExpression/parseStatements`, `match(element)`, `match(statements)`, `findMatches`, `generate(factory, bindings)` |
| `Hole` | name and type of a template parameter |
| `Bindings` | immutable hole name -> element, `get` throws for unbound holes |
| `Match` | template, matched elements, bindings |
| `Rewrite` | match and inserted replacement |
| `@BeforeTemplate`, `@AfterTemplate` | source retention markers |

## Semantics

- Structural comparison over the Spoon metamodel. Ignored: source positions, comments, implicitness, literal base,
  inferred types of expressions. Implicit list items (e.g. inferred type arguments) are dropped, implicit elements are
  never the root of a match.
- Executable references match by name, erased parameter types and declaring type or a subtype. Overloads are distinct.
- A hole matches a value expression (not a type access, `super`, annotation, write access or void expression) whose type is
  assignable to the hole type. Repeated occurrences must bind `equals` expressions.
- An `if` statement or conditional expression also matches the negated condition with swapped branches, as in
  Refaster. `@BeforeTemplate(matchSwappedBranches = false)` switches that off for rules about the condition itself
  (`IfStatementWithNegatedCondition`).
- Casts are structure. A hole occurrence with casts matches only the same casts and binds the expression without them.
- Generation clones every bound value, never copies template positions, moves template nodes to the target factory and
  fails for an unbound hole.
- `apply` rewrites inner code first, in one pass, never rematches generated code and never touches the template class.
  Statement matches in one list do not overlap.

## Examples

Thirteen rules in `src/test/java/spoon/rewrite/testclasses/examples`, applied in `RewriteRuleExamplesTest`:
NullCheckToRequireNonNull, MapGetOrDefault, CollectionIsEmpty, CollectionIsEmptyCompact, OptionalOrElse,
SimplifyBooleanReturn, RedundantTrueComparison, UnmodifiableCopy, ParseInt, ArraySum, AsListToListOf,
ConstantFirstEquals, ToStringNullSafe.

They first exposed three limits, all fixed since: type variables were not unified (MapGetOrDefault produced
`m.getOrDefault(w, "x")` on a `Map<String, Integer>`), template locals only matched equally named variables, and
varargs only matched the exact number of arguments.

## Variables, type variables, repeated holes

- Variables declared in a template (locals, loop and lambda parameters, catch variables) match any variable, consistently and injectively. The after template reuses the matched names for variables it declares with the same name.
- Type parameters of the template method and class are bound on first use, resolved through supertypes (`HashMap<String, Integer>` as `Map<K, V>` binds V = Integer) and checked on every further use. Generated code substitutes them.
- `@Repeated` holes match any number of consecutive list items, such as varargs arguments.
- `Templates.anyOf(...)` lists alternatives inside one before template.
- `@Matches` / `@NotMatches` with a `HoleMatcher`, or `where(hole, predicate)` on Template and RewriteRule, restrict holes.
- `@AlsoNegation` on the after template derives the negated rule.
- `RewriteProcessor` applies rules to the top-level types of a model. Types calling none of the methods a template needs are skipped.
- A `void` `@Placeholder` called as a statement of a block matches any number of consecutive statements; its arguments may be template-local variables, so the statements may use them. This moves whole statement sequences, e.g. the body of an `if` for pattern variables or the `else` branch of a redundant `else`.
- A cast on a hole occurrence whose type is a type variable unifies with the cast in the code (`(T) o` after `Templates.<T>isInstance(o)`), and must denote exactly the bound type, type arguments included. A placeholder argument with a cast matches only uses with that cast.
- `@Repeated` holes used outside a list position repeat the enclosing list item: `case label: return value;` with `@Repeated` `label` and `value` matches any number of cases, and the after template generates one case per match.
- Type variables bind primitive types through declarations (`T r = v;` matches `int r = x * 2;`); a value may widen to the bound primitive type.

## Refaster feature coverage

Spoon has its own equivalent of every Refaster feature and does not read Refaster's annotations: `@BeforeTemplate`/`@AfterTemplate`, `anyOf`, `@Repeated`, `asVarargs`,
`@Placeholder` (with `allowsIdentity`), `@MayOptionallyUse`, `@Matches`/`@NotMatches` with `HoleMatcher` classes, `@AlsoNegation`, `isInstance`, `clazz`, `emitComment`, `emitCommentBefore`.
`@UseImportPolicy` is ignored.

Matching follows Refaster: `a ? x : y` and `if/else` also match the negated condition with swapped branches; negation
applies De Morgan and flips comparisons; `!!x` is simplified in generated code; numeric literals compare by value;
placeholder arguments may be any expression; a hole never binds code that uses a template-local variable.

Conformance is measured by translating the rules to the Spoon API textually (annotations, `Refaster.*` to `Templates.*`,
Error Prone Support's matchers to `HoleMatcher`s in the test harness): all 1181 rules of Error Prone Support's 79 Refaster collections load, and 1178 of 1182 test methods produce
the expected output (`RewriteRules.Strategy.LARGEST_MATCH`). Three need javac-internal types (`com.sun.tools.javac`) that
JDT does not resolve, one is the deliberate constructor deviation above.

## Soundness over Refaster parity

Where Refaster accepts a match that can change behaviour, spoon.rewrite does not:

- numeric literals are equal by value only when they convert to the same type (`2` never matches `2.0`, `1000` never
  matches `1000L` outside a parameter of type `long`);
- a hole that occurs several times binds structurally identical code only, without any of the matcher's leniencies;
- a constructor matches another overload only through widening between integral types (`new BigDecimal(long)` matches
  `new BigDecimal(1)`, `new BigDecimal(double)` does not). Error Prone Support's `BigDecimalValueOf` therefore does not
  fire on `new BigDecimal(1)` and `new BigDecimal(2L)`;
- `<`, `<=`, `>`, `>=` are negated by flipping the operator only for integral operands; for floating point (NaN) and
  unknown types the negation is `!(...)`.

`INNERMOST_FIRST` plans every match on the unchanged model and applies them inner first; an enclosing match survives only
when the inner rewrites lie inside its hole values. The result no longer depends on which methods are called elsewhere
in the type.

## Rewrites that would not compile or change behaviour

Every replacement is checked before it is applied, `analyze` reports only replacements that pass:

- Moved statements (`StatementMoves`): when the after template puts the statements of a placeholder under another
  loop, switch, lambda, class or `try`, they must not contain a `return`, `break`, `continue`, `yield` or `throw`
  that leaves them. When it moves top level statements into a block, their declarations must not be used after the match.
- Type variables used by the after template must be bound.

- Checked exceptions: an added checked exception must be caught or declared at the match; a removed one must not have a
  more specific handler around the match (`getBytes("UTF-8")` inside `catch (UnsupportedEncodingException e)`, or
  `new FileInputStream(f)` inside `catch (FileNotFoundException e)`, which `Files.newInputStream` would bypass).
  Unknown declarations (noclasspath) do not block a rewrite.
- Declarations (`DeclarationConflicts`): a local variable that a statements rewrite declares in the enclosing block
  must not clash with a variable in scope there or declared later in the block, and must not capture a later use of an
  equally named field.

## Qodana conformance

Feature goal: express as many JetBrains Qodana (IntelliJ) Java inspections with local quick fixes as possible.
`src/test/resources/rewrite/qodana/rules` holds one rule per inspection or variant, with hole matchers in
`spoon.rewrite.qodana.matchers`. `QodanaRulesTest` runs each rule against a target with positive and negative
cases, compares the findings with `expected-findings.txt` (the actual findings are written to
`target/qodana-findings-actual.txt`), then applies all rules and compiles the result with javac.

Not expressible as templates yet: declarations (modifiers, fields, `extends Object`), printer level inspections
(parentheses, blocks, qualifiers), context dependent ones (last statement of a body), value transformations
(`indexOf("x")` to `indexOf('x')`), switch cases with several labels, and switch cases with several labels.

## Refactoring and analysis

`RewriteRules.apply(root, strategy)` changes the model. `RewriteRules.analyze(root)` leaves it unchanged and returns
`Finding`s in source order: rule, matched elements, position, message (first sentence of the rule's Javadoc) and the
replacement `LARGEST_MATCH` would insert. Rules without an after template are check-only and appear only as findings.

## Known limits

- Variables declared only by the after template get their template name, or a numbered variant when the name is already used in the enclosing method or by a field.
- No import management, generated code uses qualified references.
- No templates for fields, methods or classes.
- A hole must be used outside placeholder arguments, otherwise the rule is rejected when it is read.
- A placeholder or repeated hole at the top level of a statements template takes as many statements as possible
  (the rest of the block when it is the last item).
- Lists with variable length items are matched with backtracking from the left; a statement placeholder is matched
  after the items following it, so it may use holes bound there.
- `CheckedExceptions` resolves a generic `throws X` from explicit or inferred type arguments, constructor references
  and lambdas; when it cannot, the rewrite is not checked. A rewrite that removes an exception is rejected whenever a
  handler for exactly that exception (or a subtype) encloses the match, even if other code still throws it, because
  the handler would no longer see the exception of the rewritten code.
- Switch cases with several labels (`case 1, 2 ->`, `case 1: case 2:`) are not supported by repeated groups.

## Roadmap

1. **Done:** core engine, expression and statement templates, typed holes, alternatives, rule validation, 18 tests
   covering the reproduced bugs of the old engine (no clone, silent null, template positions, ignored casts, missing
   nested matches, `System.out` treated as a parameter).
2. Template local variables (alpha renaming), `Templates.anyOf`, `@Repeated` varargs holes, generic type variables.
3. `@Matches`/`@NotMatches`, `@AlsoNegation`, import handling, run Error Prone Support rules as conformance tests.
4. Fast rejection (used types/methods, as in OpenRewrite preconditions), sniper friendly reporting, processor integration.
5. Done: internal cleanup found in review (`PatternIndex` instead of parallel maps, `TypeBinding` in `Bindings`,
   `PrimitiveTypes` instead of three widening tables, `generate` returning lists, one `Rewriter` pipeline).
6. Declaration templates or hand written generators for Spoon's own code generators, then deprecate the old packages and
   remove them, including `TemplateParameter`, in the next major.

## Open questions

- Package name `spoon.rewrite`.
- Unknown types in noclasspath only match equally named types. A lenient mode?
- Bound values keep their original positions (helps the sniper printer). Keep or strip?
- Spoon's generators need class level templates. Build declaration templates or rewrite the generators by hand?
