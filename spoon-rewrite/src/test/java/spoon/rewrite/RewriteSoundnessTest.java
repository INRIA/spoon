package spoon.rewrite;

import java.util.List;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;
import spoon.rewrite.RewriteRule;
import spoon.rewrite.RewriteRules;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewriteSoundnessTest {

	private static String body(CtClass<?> type, String method) {
		return type.getMethodsByName(method).get(0).getBody().toString();
	}

	private static RewriteRule rule(String name, String before, String after, String parameters) {
		return RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class " + name + " {\n"
				+ "  @BeforeTemplate Object before(" + parameters + ") { return " + before + "; }\n"
				+ (after == null ? "" : "  @AfterTemplate Object after(" + parameters + ") { return " + after + "; }\n")
				+ "}");
	}

	@Test
	void integerLiteralDoesNotMatchFloatingLiteral() {
		RewriteRule halve = rule("Halve", "i / 2", "i >> 1", "int i");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  double f(int i) { return i / 2.0; }\n"
				+ "  int g(int i) { return i / 2; }\n"
				+ "}");

		halve.apply(target);

		assertThat(body(target, "f"), containsString("i / 2.0"));
		assertThat(body(target, "g"), containsString("i >> 1"));
	}

	@Test
	void intLiteralDoesNotMatchLongLiteral() {
		RewriteRule multiply = rule("Multiply", "i * 1000", "java.lang.Math.multiplyExact(i, 1000)", "int i");
		CtClass<?> target = Launcher.parseClass("class A { long f(int i) { return i * 1000L; } }");

		assertEquals(0, multiply.findMatches(target).size());
	}

	@Test
	void repeatedHoleNeedsIdenticalCode() {
		RewriteRule notNaN = rule("NotNaN", "x == x", "!java.lang.Double.isNaN(x)", "double x");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  boolean f(int i) { return i / 2 == i / 2.0; }\n"
				+ "  boolean g(double d) { return d == d; }\n"
				+ "}");

		notNaN.apply(target);

		assertThat(body(target, "f"), not(containsString("isNaN")));
		assertThat(body(target, "g"), containsString("Double.isNaN(d)"));
	}

	@Test
	void constructorOverloadIsOnlyWidenedBetweenIntegralTypes() {
		RewriteRule fromDouble = rule("FromDouble", "new java.math.BigDecimal(d)", "java.math.BigDecimal.valueOf(d)", "double d");
		RewriteRule fromLong = rule("FromLong", "new java.math.BigDecimal(l)", "java.math.BigDecimal.valueOf(l)", "long l");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  Object f() { return new java.math.BigDecimal(1L); }\n"
				+ "  Object g() { return new java.math.BigDecimal(1); }\n"
				+ "}");

		assertEquals(0, fromDouble.findMatches(target.getMethodsByName("f").get(0)).size());
		assertEquals(1, fromLong.findMatches(target.getMethodsByName("g").get(0)).size());
	}

	@Test
	void floatingComparisonIsNotNegatedByFlippingTheOperator() {
		RewriteRule sign = rule("Sign", "d >= 0 ? 1 : -1", "java.lang.Math.signum(d) >= 0 ? 1 : -1", "double d");
		RewriteRule intSign = rule("IntSign", "i >= 0 ? 1 : -1", "java.lang.Integer.signum(i) >= 0 ? 1 : -1", "int i");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  int f(double d) { return d < 0 ? -1 : 1; }\n"
				+ "  int g(int i) { return i < 0 ? -1 : 1; }\n"
				+ "}");

		assertEquals(0, sign.findMatches(target.getMethodsByName("f").get(0)).size());
		assertEquals(1, intSign.findMatches(target.getMethodsByName("g").get(0)).size());
	}

	@Test
	void innermostFirstDoesNotRematchGeneratedCode() {
		RewriteRule isEmpty = rule("IsEmpty", "s.length() == 0", "s.isEmpty()", "String s");
		RewriteRule notIsEmpty = rule("NotIsEmpty", "!s.isEmpty()", "s.length() > 0", "String s");
		RewriteRules rules = RewriteRules.of(List.of(isEmpty, notIsEmpty));
		CtClass<?> alone = Launcher.parseClass("class A { boolean f(String x) { return !(x.length() == 0); } }");
		CtClass<?> withOther = Launcher.parseClass("class A {\n"
				+ "  boolean f(String x) { return !(x.length() == 0); }\n"
				+ "  boolean g(String y) { return y.isEmpty(); }\n"
				+ "}");

		rules.apply(alone, RewriteRules.Strategy.INNERMOST_FIRST);
		rules.apply(withOther, RewriteRules.Strategy.INNERMOST_FIRST);

		assertThat(body(alone, "f"), containsString("!x.isEmpty()"));
		assertThat(body(withOther, "f"), containsString("!x.isEmpty()"));
	}

	@Test
	void innermostFirstRewritesInsideHoleValues() {
		RewriteRule isEmpty = rule("IsEmpty", "s.length() == 0", "s.isEmpty()", "String s");
		RewriteRule objectsEquals = rule("ObjectsEquals", "a.equals(b)", "java.util.Objects.equals(a, b)", "Boolean a, Object b");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(String x, Object y) { return Boolean.valueOf(x.length() == 0).equals(y); } }");

		RewriteRules.of(List.of(isEmpty, objectsEquals)).apply(target, RewriteRules.Strategy.INNERMOST_FIRST);

		assertTrue(body(target, "f").contains("Objects.equals(java.lang.Boolean.valueOf(x.isEmpty()), y)")
				|| body(target, "f").contains("Objects.equals(Boolean.valueOf(x.isEmpty()), y)"), body(target, "f"));
	}

	@Test
	void rewriteThatMakesACatchUnreachableIsSkipped() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Utf8 {\n"
				+ "  @BeforeTemplate byte[] before(String s) throws java.io.UnsupportedEncodingException { return s.getBytes(\"UTF-8\"); }\n"
				+ "  @AfterTemplate byte[] after(String s) { return s.getBytes(java.nio.charset.StandardCharsets.UTF_8); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  byte[] f(String s) { try { return s.getBytes(\"UTF-8\"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); } }\n"
				+ "  byte[] g(String s) throws java.io.IOException { return s.getBytes(\"UTF-8\"); }\n"
				+ "}");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("s.getBytes(\"UTF-8\")"));
		assertThat(body(target, "g"), containsString("StandardCharsets.UTF_8"));
	}

	@Test
	void rewriteThatBypassesASpecificCatchIsSkipped() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class FilesInput {\n"
				+ "  @BeforeTemplate java.io.InputStream before(java.io.File f) throws java.io.IOException { return new java.io.FileInputStream(f); }\n"
				+ "  @AfterTemplate java.io.InputStream after(java.io.File f) throws java.io.IOException { return java.nio.file.Files.newInputStream(f.toPath()); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  Object f(java.io.File f) { try { return new java.io.FileInputStream(f); } catch (java.io.FileNotFoundException e) { return null; } }\n"
				+ "  Object g(java.io.File f) { try { return new java.io.FileInputStream(f); } catch (java.io.IOException e) { return null; } }\n"
				+ "}");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("new FileInputStream(f)"));
		assertThat(body(target, "g"), containsString("Files.newInputStream"));
	}

	@Test
	void movedDeclarationMayNotClashWithAnotherDeclaration() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "abstract class RedundantElse {\n"
				+ "  @Placeholder abstract void then();\n"
				+ "  @Placeholder abstract void otherwise();\n"
				+ "  @BeforeTemplate void before(boolean c) { if (c) { then(); return; } else { otherwise(); } }\n"
				+ "  @AfterTemplate void after(boolean c) { if (c) { then(); return; } otherwise(); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  void f(boolean c) { if (c) { return; } else { int y = 1; System.out.println(y); } }\n"
				+ "  void g(boolean c) { if (c) { return; } else { int y = 1; System.out.println(y); } int y = 2; System.out.println(y); }\n"
				+ "}");

		assertEquals(1, rule.apply(target).size());

		assertThat(body(target, "f"), not(containsString("else")));
		assertThat(body(target, "g"), containsString("else"));
	}
}
