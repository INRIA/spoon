package spoon.rewrite;

import java.util.List;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;
import spoon.reflect.declaration.CtType;
import spoon.rewrite.Rewrite;
import spoon.rewrite.RewriteRule;
import spoon.rewrite.testclasses.examples.ArraySum;
import spoon.rewrite.testclasses.examples.AsListToListOf;
import spoon.rewrite.testclasses.examples.CollectionIsEmpty;
import spoon.rewrite.testclasses.examples.CollectionIsEmptyCompact;
import spoon.rewrite.testclasses.examples.ConstantFirstEquals;
import spoon.rewrite.testclasses.examples.ExamplesTarget;
import spoon.rewrite.testclasses.examples.MapGetOrDefault;
import spoon.rewrite.testclasses.examples.NullCheckToRequireNonNull;
import spoon.rewrite.testclasses.examples.OptionalOrElse;
import spoon.rewrite.testclasses.examples.ParseInt;
import spoon.rewrite.testclasses.examples.RedundantTrueComparison;
import spoon.rewrite.testclasses.examples.SimplifyBooleanReturn;
import spoon.rewrite.testclasses.examples.ToStringNullSafe;
import spoon.rewrite.testclasses.examples.UnmodifiableCopy;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RewriteRuleExamplesTest {

	private static final String DIR = "src/test/java/spoon/rewrite/testclasses/examples/";

	private CtClass<?> target;

	private List<Rewrite> apply(Class<?> rule) {
		Launcher launcher = new Launcher();
		launcher.addInputResource(DIR + rule.getSimpleName() + ".java");
		launcher.addInputResource(DIR + "ExamplesTarget.java");
		launcher.getEnvironment().setComplianceLevel(17);
		launcher.buildModel();
		CtType<?> templateType = launcher.getFactory().Type().get(rule);
		target = (CtClass<?>) launcher.getFactory().Type().get(ExamplesTarget.class);
		return RewriteRule.of(templateType).apply(target);
	}

	private String body(String method) {
		return target.getMethodsByName(method).get(0).getBody().toString();
	}

	@Test
	void nullCheckBecomesRequireNonNull() {
		List<Rewrite> rewrites = apply(NullCheckToRequireNonNull.class);

		assertEquals(2, rewrites.size());
		assertThat(body("checkName"), containsString("Objects.requireNonNull(name, \"name\")"));
		assertThat(body("checkWithoutBraces"), containsString("Objects.requireNonNull(value, \"value must not be null\")"));
		assertThat(body("checkOtherException"), containsString("IllegalArgumentException"));
	}

	@Test
	void containsKeyThenGetBecomesGetOrDefault() {
		List<Rewrite> rewrites = apply(MapGetOrDefault.class);

		assertEquals(2, rewrites.size());
		assertThat(body("lookup"), containsString("counts.getOrDefault(word, 0)"));
		assertThat(body("lookupNegated"), containsString("counts.getOrDefault(word, -1)"));
		assertThat(body("lookupOtherKey"), containsString("counts.get(other)"));
		assertThat(body("lookupWrongFallback"), containsString("\"missing\""));
		assertThat(body("lookupWrongFallback"), not(containsString("getOrDefault")));
	}

	@Test
	void loopsMatchWhateverTheirVariablesAreNamed() {
		List<Rewrite> rewrites = apply(ArraySum.class);

		assertEquals(2, rewrites.size());
		assertThat(body("total"), containsString("return java.util.Arrays.stream(prices).sum();"));
		assertThat(body("totalForEach"), containsString("return java.util.Arrays.stream(amounts).sum();"));
		assertThat(body("totalOfOtherArray"), containsString("ys[i]"));
		assertThat(body("totalWithOtherIndex"), containsString("xs[j]"));
	}

	@Test
	void afterTemplateReusesMatchedVariableNames() {
		List<Rewrite> rewrites = apply(ToStringNullSafe.class);

		assertEquals(1, rewrites.size());
		assertThat(body("printOrder"), containsString("java.lang.String line = java.lang.String.valueOf(order);"));
		assertThat(body("printOrder"), containsString("java.lang.System.out.println(line);"));
	}

	@Test
	void repeatedHoleMatchesAnyNumberOfArguments() {
		List<Rewrite> rewrites = apply(AsListToListOf.class);

		assertEquals(3, rewrites.size());
		assertThat(body("names"), containsString("java.util.List.of(\"ada\", \"grace\", \"linus\")"));
		assertThat(body("single"), containsString("java.util.List.of(42)"));
		assertThat(body("none"), containsString("java.util.List.of()"));
	}

	@Test
	void sizeComparisonsBecomeIsEmpty() {
		List<Rewrite> rewrites = apply(CollectionIsEmpty.class);

		assertEquals(3, rewrites.size());
		assertThat(body("emptyList"), containsString("list.isEmpty()"));
		assertThat(body("emptySet"), containsString("set.isEmpty()"));
		assertThat(body("emptyCopy"), containsString("new java.util.HashSet<>(list).isEmpty()"));
		assertThat(body("emptyBox"), containsString("box.size() == 0"));
	}

	@Test
	void anyOfWithAlsoNegationCoversBothDirections() {
		List<Rewrite> rewrites = apply(CollectionIsEmptyCompact.class);

		assertEquals(6, rewrites.size());
		assertThat(body("emptyList"), containsString("list.isEmpty()"));
		assertThat(body("emptySet"), containsString("set.isEmpty()"));
		assertThat(body("hasNames"), containsString("!names.isEmpty()"));
		assertThat(body("hasItems"), containsString("!items.isEmpty()"));
		assertThat(body("hasEntries"), containsString("!counts.keySet().isEmpty()"));
		assertThat(body("emptyBox"), containsString("box.size() == 0"));
	}

	@Test
	void holeMatcherRestrictsTheHole() {
		List<Rewrite> rewrites = apply(ConstantFirstEquals.class);

		assertEquals(1, rewrites.size());
		assertThat(body("isAdmin"), containsString("\"admin\".equals(role)"));
		assertThat(body("sameRole"), containsString("java.util.Objects.equals(role, other)"));
	}

	@Test
	void optionalConditionalBecomesOrElse() {
		List<Rewrite> rewrites = apply(OptionalOrElse.class);

		assertEquals(2, rewrites.size());
		assertThat(body("firstOrDefault"), containsString("first.orElse(\"none\")"));
		assertThat(body("firstOrElseEmpty"), containsString("first.orElse(fallback)"));
	}

	@Test
	void booleanIfElseBecomesReturnOfCondition() {
		List<Rewrite> rewrites = apply(SimplifyBooleanReturn.class);

		assertEquals(2, rewrites.size());
		assertThat(body("isAdult"), containsString("return age >= 18;"));
		assertThat(body("isAdult"), not(containsString("if")));
		assertThat(body("isPositive"), containsString("return value > 0;"));
		assertThat(body("isNegative"), containsString("if"));
	}

	@Test
	void comparisonWithTrueIsRemoved() {
		List<Rewrite> rewrites = apply(RedundantTrueComparison.class);

		assertEquals(2, rewrites.size());
		assertThat(body("flagSet"), containsString("return flag;"));
		assertThat(body("flagConditional"), containsString("return a && b;"));
	}

	@Test
	void unmodifiableCopyBecomesListCopyOf() {
		List<Rewrite> rewrites = apply(UnmodifiableCopy.class);

		assertEquals(1, rewrites.size());
		assertThat(body("snapshot"), containsString("List.copyOf(names)"));
	}

	@Test
	void boxingRoundTripBecomesParseInt() {
		List<Rewrite> rewrites = apply(ParseInt.class);

		assertEquals(2, rewrites.size());
		assertThat(body("parse"), containsString("Integer.parseInt(text.trim())"));
		assertThat(body("parseLegacy"), containsString("Integer.parseInt(text)"));
	}
}
