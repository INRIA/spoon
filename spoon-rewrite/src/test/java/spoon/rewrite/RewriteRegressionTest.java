package spoon.rewrite;

import java.util.List;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static spoon.rewrite.RewriteTestSupport.body;
import static spoon.rewrite.RewriteTestSupport.STRING_IS_EMPTY;

class RewriteRegressionTest {

	@Test
	void largestMatchGivesEachRewriteItsOwnFreshName() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Print {
				  @BeforeTemplate void before(Object x) { System.out.println(x); }
				  @AfterTemplate void after(Object x) { String result = String.valueOf(x); System.out.println(result); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { void f(Object a, Object b) { System.out.println(a); System.out.println(b); } }");
		RewriteRules.of(List.of(rule)).apply(target, RewriteRules.Strategy.LARGEST_MATCH);
		String b = body(target, "f");
		assertTrue(b.contains("result2"), b);
	}

	@Test
	void innermostFirstGivesEachRewriteItsOwnFreshName() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Print {
				  @BeforeTemplate void before(Object x) { System.out.println(x); }
				  @AfterTemplate void after(Object x) { String result = String.valueOf(x); System.out.println(result); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { void f(Object a, Object b) { System.out.println(a); System.out.println(b); } }");
		RewriteRules.of(List.of(rule)).apply(target, RewriteRules.Strategy.INNERMOST_FIRST);
		String b = body(target, "f");
		assertTrue(b.contains("result2"), b);
	}

	@Test
	void ruleRejectedBySafetyCheckDoesNotBlockLaterRule() {
		RewriteRule unsafe = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Utf8 {
				  @BeforeTemplate byte[] before(String s) throws java.io.UnsupportedEncodingException { return s.getBytes("UTF-8"); }
				  @AfterTemplate byte[] after(String s) { return s.getBytes(java.nio.charset.StandardCharsets.UTF_8); }
				}""");
		RewriteRule safe = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Trim {
				  @BeforeTemplate byte[] before(String s) throws java.io.UnsupportedEncodingException { return s.getBytes("UTF-8"); }
				  @AfterTemplate byte[] after(String s) throws java.io.UnsupportedEncodingException { return s.toString().getBytes("UTF-8"); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { byte[] f(String s) { try { return s.getBytes(\"UTF-8\"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); } } }");
		RewriteRules.of(List.of(unsafe, safe)).apply(target, RewriteRules.Strategy.INNERMOST_FIRST);
		assertTrue(body(target, "f").contains("s.toString()"), body(target, "f"));
	}

	@Test
	void wideningTypeVariableRespectsItsBound() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class NumEq<T extends Number> {
				  @BeforeTemplate boolean before(T a, T b) { return a.equals(b); }
				  @AfterTemplate boolean after(T a, T b) { return a.doubleValue() == b.doubleValue(); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(Integer i, Object o) { return i.equals(o); } }");
		assertEquals(0, rule.findMatches(target).size());
	}

	@Test
	void wildcardHoleChecksItsBound() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class FirstIsZero {
				  @BeforeTemplate boolean before(java.util.List<? extends Number> l) { return l.isEmpty(); }
				  @AfterTemplate boolean after(java.util.List<? extends Number> l) { return l.size() == 0; }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(java.util.List<String> s) { return s.isEmpty(); } }");
		assertEquals(0, rule.findMatches(target).size());
	}

	@Test
	void findMatchesSetsTheRule() {
		CtClass<?> target = Launcher.parseClass("class A { boolean f(String s) { return s.length() == 0; } }");
		assertSame(STRING_IS_EMPTY, STRING_IS_EMPTY.findMatches(target).get(0).getRule().orElseThrow());
	}

	@Test
	void holeOnlyUsedInPlaceholderArgumentsIsRejected() {
		assertThrows(spoon.SpoonException.class, () -> RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class Trimmed {
				  @Placeholder abstract boolean test(String v);
				  @BeforeTemplate boolean before(String s) { return test(s.trim()); }
				  @AfterTemplate boolean after(String s) { return test(s.strip()); }
				}"""));
	}

	@Test
	void placeholderArgumentMayPrecedeTheHoleInTheSameList() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class Both {
				  @Placeholder abstract int use(String v);
				  @BeforeTemplate int before(String s) { return Math.max(use(s), s.length()); }
				  @AfterTemplate int after(String s) { return Math.max(s.length(), use(s)); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { int f(String s) { return Math.max(s.indexOf('x'), s.length()); } }");
		assertEquals(1, rule.findMatches(target).size());
	}

	@Test
	void castHoleDoesNotCaptureTemplateLocal() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Cast {
				  @BeforeTemplate void before(Object x) { String s = "a"; System.out.println((Object) x); }
				  @AfterTemplate void after(Object x) { System.out.println((Object) x); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { void f() { String s = \"a\"; System.out.println((Object) s); } }");
		assertEquals(0, rule.findMatches(target).size());
	}

	@Test
	void castHoleConditionSeesTheContext() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Cast {
				  @BeforeTemplate void before(Object x) { System.out.println((Object) x); }
				  @AfterTemplate void after(Object x) { System.out.println(x); }
				}""").where("x", e -> e.isParentInitialized());
		CtClass<?> target = Launcher.parseClass("class A { void f(String s) { System.out.println((Object) s); } }");
		assertEquals(1, rule.findMatches(target).size());
	}

	@Test
	void numericLiteralConversionUsesTheArgumentPosition() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Rotate {
				  @BeforeTemplate long before() { return Long.rotateLeft(1L, 1); }
				  @AfterTemplate long after() { return 2L; }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { long f() { return Long.rotateLeft(1, 1); } }");
		assertEquals(1, rule.findMatches(target).size());
	}
}
