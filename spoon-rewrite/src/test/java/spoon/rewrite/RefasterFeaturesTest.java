package spoon.rewrite;

import java.util.List;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;
import spoon.rewrite.Finding;
import spoon.rewrite.RewriteRule;
import spoon.rewrite.RewriteRules;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefasterFeaturesTest {

	private static String body(CtClass<?> type, String method) {
		return type.getMethodsByName(method).get(0).getBody().toString();
	}

	@Test
	void placeholderTakesExpressionArgumentsAndBecomesLambdaBody() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*; import java.util.Optional;\n"
				+ "abstract class OptionalMap<T, R> {\n"
				+ "  @Placeholder abstract R map(T value);\n"
				+ "  @BeforeTemplate R before(Optional<T> o) { return o.isPresent() ? map(o.get()) : null; }\n"
				+ "  @AfterTemplate R after(Optional<T> o) { return o.map(v -> map(v)).orElse(null); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  Integer f(java.util.Optional<String> s) { return s.isPresent() ? s.get().length() : null; }\n"
				+ "  Integer g(java.util.Optional<String> s) { return s.isPresent() ? 1 : null; }\n"
				+ "}");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("s.map(v -> v.length()).orElse(null)"));
		assertThat(body(target, "g"), containsString("s.isPresent() ? 1 : null"));
	}

	@Test
	void repeatedHoleMatchesVarargs() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Formatted {\n"
				+ "  @BeforeTemplate String before(String format, @Repeated Object args) { return String.format(format, args); }\n"
				+ "  @AfterTemplate String after(String format, @Repeated Object args) { return format.formatted(args); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { String f(int a, int b) { return String.format(\"%d %d\", a, b); } }");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("\"%d %d\".formatted(a, b)"));
	}

	@Test
	void conditionalMatchesWithNegatedConditionAndSwappedBranches() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class RequireNonNullElse<T> {\n"
				+ "  @BeforeTemplate T before(T value, T fallback) { return value != null ? value : fallback; }\n"
				+ "  @AfterTemplate T after(T value, T fallback) { return java.util.Objects.requireNonNullElse(value, fallback); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { String f(String s) { return s == null ? \"x\" : s; } }");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("Objects.requireNonNullElse(s, \"x\")"));
	}

	@Test
	void numericLiteralsMatchByValue() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class BigDecimalZero {\n"
				+ "  @BeforeTemplate java.math.BigDecimal before() { return java.math.BigDecimal.valueOf(0); }\n"
				+ "  @AfterTemplate java.math.BigDecimal after() { return java.math.BigDecimal.ZERO; }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { Object f() { return java.math.BigDecimal.valueOf(0L); } }");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("BigDecimal.ZERO"));
	}

	@Test
	void isInstanceBindsTheTestedType() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class ClassIsInstance<T> {\n"
				+ "  @BeforeTemplate boolean before(Object o) { return Templates.<T>isInstance(o); }\n"
				+ "  @AfterTemplate boolean after(Object o) { return Templates.<T>clazz().isInstance(o); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(Object x) { return x instanceof String; } }");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("String.class.isInstance(x)"));
	}

	@Test
	void largestMatchPrefersTheEnclosingRule() {
		RewriteRule isEmpty = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class IsEmpty {\n"
				+ "  @BeforeTemplate boolean before(String s) { return s.length() == 0; }\n"
				+ "  @AfterTemplate boolean after(String s) { return s.isEmpty(); }\n"
				+ "}");
		RewriteRule notEmpty = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class NotEmpty {\n"
				+ "  @BeforeTemplate boolean before(String s) { return !(s.length() == 0); }\n"
				+ "  @AfterTemplate boolean after(String s) { return s.length() > 0; }\n"
				+ "}");
		RewriteRules rules = RewriteRules.of(List.of(isEmpty, notEmpty));
		String code = "class A { boolean f(String x) { return !(x.length() == 0); } }";
		CtClass<?> innermost = Launcher.parseClass(code);
		CtClass<?> largest = Launcher.parseClass(code);

		rules.apply(innermost, RewriteRules.Strategy.INNERMOST_FIRST);
		rules.apply(largest, RewriteRules.Strategy.LARGEST_MATCH);

		assertThat(body(innermost, "f"), containsString("!x.isEmpty()"));
		assertThat(body(largest, "f"), containsString("x.length() > 0"));
	}

	@Test
	void analyzeReportsFindingsWithoutChangingTheModel() {
		RewriteRule isEmpty = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class IsEmpty {\n"
				+ "  @BeforeTemplate boolean before(String s) { return s.length() == 0; }\n"
				+ "  @AfterTemplate boolean after(String s) { return s.isEmpty(); }\n"
				+ "}");
		RewriteRule selfEquals = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class SelfEquals {\n"
				+ "  @BeforeTemplate boolean before(Object o) { return o.equals(o); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  boolean f(String x) { return x.length() == 0; }\n"
				+ "  boolean g(Object y) { return y.equals(y); }\n"
				+ "}");
		String before = target.toString();

		List<Finding> findings = RewriteRules.of(List.of(isEmpty, selfEquals)).analyze(target);

		assertEquals(before, target.toString());
		assertEquals(2, findings.size());
		assertEquals("IsEmpty", findings.get(0).getRule().getName());
		assertEquals("x.length() == 0", findings.get(0).getMatchedElements().get(0).toString());
		assertEquals("x.isEmpty()", findings.get(0).getReplacementText().orElseThrow());
		assertEquals("SelfEquals", findings.get(1).getRule().getName());
		assertFalse(findings.get(1).getReplacement().isPresent());
		assertTrue(findings.get(1).toString().contains("y.equals(y)"));
	}
}
