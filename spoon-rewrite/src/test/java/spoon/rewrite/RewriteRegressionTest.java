package spoon.rewrite;

import java.util.List;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewriteRegressionTest {

	private static String body(CtClass<?> type, String method) {
		return type.getMethodsByName(method).get(0).getBody().toString();
	}

	@Test
	void largestMatchGivesEachRewriteItsOwnFreshName() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Print {\n"
				+ "  @BeforeTemplate void before(Object x) { System.out.println(x); }\n"
				+ "  @AfterTemplate void after(Object x) { String result = String.valueOf(x); System.out.println(result); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { void f(Object a, Object b) { System.out.println(a); System.out.println(b); } }");
		RewriteRules.of(List.of(rule)).apply(target, RewriteRules.Strategy.LARGEST_MATCH);
		String b = body(target, "f");
		assertTrue(b.contains("result2"), b);
	}

	@Test
	void innermostFirstGivesEachRewriteItsOwnFreshName() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Print {\n"
				+ "  @BeforeTemplate void before(Object x) { System.out.println(x); }\n"
				+ "  @AfterTemplate void after(Object x) { String result = String.valueOf(x); System.out.println(result); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { void f(Object a, Object b) { System.out.println(a); System.out.println(b); } }");
		RewriteRules.of(List.of(rule)).apply(target, RewriteRules.Strategy.INNERMOST_FIRST);
		String b = body(target, "f");
		assertTrue(b.contains("result2"), b);
	}

	@Test
	void ruleRejectedBySafetyCheckDoesNotBlockLaterRule() {
		RewriteRule unsafe = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Utf8 {\n"
				+ "  @BeforeTemplate byte[] before(String s) throws java.io.UnsupportedEncodingException { return s.getBytes(\"UTF-8\"); }\n"
				+ "  @AfterTemplate byte[] after(String s) { return s.getBytes(java.nio.charset.StandardCharsets.UTF_8); }\n"
				+ "}");
		RewriteRule safe = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Trim {\n"
				+ "  @BeforeTemplate byte[] before(String s) throws java.io.UnsupportedEncodingException { return s.getBytes(\"UTF-8\"); }\n"
				+ "  @AfterTemplate byte[] after(String s) throws java.io.UnsupportedEncodingException { return s.toString().getBytes(\"UTF-8\"); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { byte[] f(String s) { try { return s.getBytes(\"UTF-8\"); } catch (java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); } } }");
		RewriteRules.of(List.of(unsafe, safe)).apply(target, RewriteRules.Strategy.INNERMOST_FIRST);
		assertTrue(body(target, "f").contains("s.toString()"), body(target, "f"));
	}

	@Test
	void wideningTypeVariableRespectsItsBound() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class NumEq<T extends Number> {\n"
				+ "  @BeforeTemplate boolean before(T a, T b) { return a.equals(b); }\n"
				+ "  @AfterTemplate boolean after(T a, T b) { return a.doubleValue() == b.doubleValue(); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(Integer i, Object o) { return i.equals(o); } }");
		assertEquals(0, rule.findMatches(target).size());
	}

	@Test
	void wildcardHoleChecksItsBound() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class FirstIsZero {\n"
				+ "  @BeforeTemplate boolean before(java.util.List<? extends Number> l) { return l.isEmpty(); }\n"
				+ "  @AfterTemplate boolean after(java.util.List<? extends Number> l) { return l.size() == 0; }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(java.util.List<String> s) { return s.isEmpty(); } }");
		assertEquals(0, rule.findMatches(target).size());
	}

	@Test
	void findMatchesSetsTheRule() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Len {\n"
				+ "  @BeforeTemplate boolean before(String s) { return s.length() == 0; }\n"
				+ "  @AfterTemplate boolean after(String s) { return s.isEmpty(); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(String s) { return s.length() == 0; } }");
		assertTrue(rule.findMatches(target).get(0).getRule().isPresent());
	}

	@Test
	void holeOnlyUsedInPlaceholderArgumentsIsRejected() {
		assertThrows(spoon.SpoonException.class, () -> RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "abstract class Trimmed {\n"
				+ "  @Placeholder abstract boolean test(String v);\n"
				+ "  @BeforeTemplate boolean before(String s) { return test(s.trim()); }\n"
				+ "  @AfterTemplate boolean after(String s) { return test(s.strip()); }\n"
				+ "}"));
	}

	@Test
	void placeholderArgumentMayPrecedeTheHoleInTheSameList() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "abstract class Both {\n"
				+ "  @Placeholder abstract int use(String v);\n"
				+ "  @BeforeTemplate int before(String s) { return Math.max(use(s), s.length()); }\n"
				+ "  @AfterTemplate int after(String s) { return Math.max(s.length(), use(s)); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { int f(String s) { return Math.max(s.indexOf('x'), s.length()); } }");
		assertEquals(1, rule.findMatches(target).size());
	}
}
