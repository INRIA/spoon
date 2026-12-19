package spoon.rewrite;

import java.util.List;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static spoon.rewrite.RewriteTestSupport.body;
import static spoon.rewrite.RewriteTestSupport.STRING_IS_EMPTY;

class RewriteSoundnessTest {

	@Test
	void integerLiteralDoesNotMatchFloatingLiteral() {
		RewriteRule halve = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Halve {
				  @BeforeTemplate Object before(int i) { return i / 2; }
				  @AfterTemplate Object after(int i) { return i >> 1; }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  double f(int i) { return i / 2.0; }
				  int g(int i) { return i / 2; }
				}""");

		halve.apply(target);

		assertThat(body(target, "f"), containsString("i / 2.0"));
		assertThat(body(target, "g"), containsString("i >> 1"));
	}

	@Test
	void intLiteralDoesNotMatchLongLiteral() {
		RewriteRule multiply = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Multiply {
				  @BeforeTemplate Object before(int i) { return i * 1000; }
				  @AfterTemplate Object after(int i) { return java.lang.Math.multiplyExact(i, 1000); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { long f(int i) { return i * 1000L; } }");

		assertEquals(0, multiply.findMatches(target).size());
	}

	@Test
	void repeatedHoleNeedsIdenticalCode() {
		RewriteRule notNaN = RewriteRule.parse("""
				import spoon.rewrite.*;

				class NotNaN {
				  @BeforeTemplate Object before(double x) { return x == x; }
				  @AfterTemplate Object after(double x) { return !java.lang.Double.isNaN(x); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  boolean f(int i) { return i / 2 == i / 2.0; }
				  boolean g(double d) { return d == d; }
				}""");

		notNaN.apply(target);

		assertThat(body(target, "f"), not(containsString("isNaN")));
		assertThat(body(target, "g"), containsString("Double.isNaN(d)"));
	}

	@Test
	void constructorOverloadIsOnlyWidenedBetweenIntegralTypes() {
		RewriteRule fromDouble = RewriteRule.parse("""
				import spoon.rewrite.*;

				class FromDouble {
				  @BeforeTemplate Object before(double d) { return new java.math.BigDecimal(d); }
				  @AfterTemplate Object after(double d) { return java.math.BigDecimal.valueOf(d); }
				}""");
		RewriteRule fromLong = RewriteRule.parse("""
				import spoon.rewrite.*;

				class FromLong {
				  @BeforeTemplate Object before(long l) { return new java.math.BigDecimal(l); }
				  @AfterTemplate Object after(long l) { return java.math.BigDecimal.valueOf(l); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  Object f() { return new java.math.BigDecimal(1L); }
				  Object g() { return new java.math.BigDecimal(1); }
				}""");

		assertEquals(0, fromDouble.findMatches(target.getMethodsByName("f").get(0)).size());
		assertEquals(1, fromLong.findMatches(target.getMethodsByName("g").get(0)).size());
	}

	@Test
	void floatingComparisonIsNotNegatedByFlippingTheOperator() {
		RewriteRule sign = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Sign {
				  @BeforeTemplate Object before(double d) { return d >= 0 ? 1 : -1; }
				  @AfterTemplate Object after(double d) { return java.lang.Math.signum(d) >= 0 ? 1 : -1; }
				}""");
		RewriteRule intSign = RewriteRule.parse("""
				import spoon.rewrite.*;

				class IntSign {
				  @BeforeTemplate Object before(int i) { return i >= 0 ? 1 : -1; }
				  @AfterTemplate Object after(int i) { return java.lang.Integer.signum(i) >= 0 ? 1 : -1; }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  int f(double d) { return d < 0 ? -1 : 1; }
				  int g(int i) { return i < 0 ? -1 : 1; }
				}""");

		assertEquals(0, sign.findMatches(target.getMethodsByName("f").get(0)).size());
		assertEquals(1, intSign.findMatches(target.getMethodsByName("g").get(0)).size());
	}

	@Test
	void innermostFirstDoesNotRematchGeneratedCode() {
		RewriteRule notIsEmpty = RewriteRule.parse("""
				import spoon.rewrite.*;

				class NotIsEmpty {
				  @BeforeTemplate Object before(String s) { return !s.isEmpty(); }
				  @AfterTemplate Object after(String s) { return s.length() > 0; }
				}""");
		RewriteRules rules = RewriteRules.of(List.of(STRING_IS_EMPTY, notIsEmpty));
		CtClass<?> alone = Launcher.parseClass("class A { boolean f(String x) { return !(x.length() == 0); } }");
		CtClass<?> withOther = Launcher.parseClass("""
				class A {
				  boolean f(String x) { return !(x.length() == 0); }
				  boolean g(String y) { return y.isEmpty(); }
				}""");

		rules.apply(alone, RewriteRules.Strategy.INNERMOST_FIRST);
		rules.apply(withOther, RewriteRules.Strategy.INNERMOST_FIRST);

		assertThat(body(alone, "f"), containsString("!x.isEmpty()"));
		assertThat(body(withOther, "f"), containsString("!x.isEmpty()"));
	}

	@Test
	void innermostFirstRewritesInsideHoleValues() {
		RewriteRule objectsEquals = RewriteRule.parse("""
				import spoon.rewrite.*;

				class ObjectsEquals {
				  @BeforeTemplate Object before(Boolean a, Object b) { return a.equals(b); }
				  @AfterTemplate Object after(Boolean a, Object b) { return java.util.Objects.equals(a, b); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(String x, Object y) { return Boolean.valueOf(x.length() == 0).equals(y); } }");

		RewriteRules.of(List.of(STRING_IS_EMPTY, objectsEquals)).apply(target, RewriteRules.Strategy.INNERMOST_FIRST);

		assertTrue(body(target, "f").contains("Objects.equals(java.lang.Boolean.valueOf(x.isEmpty()), y)")
				|| body(target, "f").contains("Objects.equals(Boolean.valueOf(x.isEmpty()), y)"), body(target, "f"));
	}

	@Test
	void rewriteThatMakesACatchUnreachableIsSkipped() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Utf8 {
				  @BeforeTemplate byte[] before(String s) throws java.io.UnsupportedEncodingException { return s.getBytes("UTF-8"); }
				  @AfterTemplate byte[] after(String s) { return s.getBytes(java.nio.charset.StandardCharsets.UTF_8); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  byte[] f(String s) { try { return s.getBytes("UTF-8"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); } }
				  byte[] g(String s) throws java.io.IOException { return s.getBytes("UTF-8"); }
				}""");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("s.getBytes(\"UTF-8\")"));
		assertThat(body(target, "g"), containsString("StandardCharsets.UTF_8"));
	}

	@Test
	void rewriteThatBypassesASpecificCatchIsSkipped() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class FilesInput {
				  @BeforeTemplate java.io.InputStream before(java.io.File f) throws java.io.IOException { return new java.io.FileInputStream(f); }
				  @AfterTemplate java.io.InputStream after(java.io.File f) throws java.io.IOException { return java.nio.file.Files.newInputStream(f.toPath()); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  Object f(java.io.File f) { try { return new java.io.FileInputStream(f); } catch (java.io.FileNotFoundException e) { return null; } }
				  Object g(java.io.File f) { try { return new java.io.FileInputStream(f); } catch (java.io.IOException e) { return null; } }
				}""");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("new FileInputStream(f)"));
		assertThat(body(target, "g"), containsString("Files.newInputStream"));
	}

	@Test
	void movedDeclarationMayNotClashWithAnotherDeclaration() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class RedundantElse {
				  @Placeholder abstract void then();
				  @Placeholder abstract void otherwise();
				  @BeforeTemplate void before(boolean c) { if (c) { then(); return; } else { otherwise(); } }
				  @AfterTemplate void after(boolean c) { if (c) { then(); return; } otherwise(); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  void f(boolean c) { if (c) { return; } else { int y = 1; System.out.println(y); } }
				  void g(boolean c) { if (c) { return; } else { int y = 1; System.out.println(y); } int y = 2; System.out.println(y); }
				}""");

		assertEquals(1, rule.apply(target).size());

		assertThat(body(target, "f"), not(containsString("else")));
		assertThat(body(target, "g"), containsString("else"));
	}
}
