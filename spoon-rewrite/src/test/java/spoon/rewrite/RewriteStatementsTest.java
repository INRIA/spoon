package spoon.rewrite;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;
import spoon.rewrite.RewriteRule;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RewriteStatementsTest {

	private static String body(CtClass<?> type, String method) {
		return type.getMethodsByName(method).get(0).getBody().toString();
	}

	private static final RewriteRule PATTERN_VARIABLE = RewriteRule.parse("import spoon.rewrite.*;\n"
			+ "abstract class PatternVariable<T> {\n"
			+ "  @Placeholder abstract void body(@MayOptionallyUse T value);\n"
			+ "  @BeforeTemplate void before(Object o) { if (Templates.<T>isInstance(o)) { T cast = (T) o; body(cast); } }\n"
			+ "  @AfterTemplate void after(Object o) { if (o instanceof T cast) { body(cast); } }\n"
			+ "}");

	@Test
	void voidPlaceholderMatchesAnyNumberOfStatements() {
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  void many(Object o) { if (o instanceof String) { String s = (String) o; int n = s.length(); if (n > 2) { return; } System.out.println(s + n); } }\n"
				+ "  void none(Object o) { if (o instanceof String) { String s = (String) o; } }\n"
				+ "  void otherFirst(Object o) { if (o instanceof String) { System.out.println(o); String s = (String) o; } }\n"
				+ "}");

		assertEquals(2, PATTERN_VARIABLE.apply(target).size());

		assertThat(body(target, "many"), containsString("if (o instanceof String s) {"));
		assertThat(body(target, "many"), containsString("System.out.println(s + n);"));
		assertThat(body(target, "none"), containsString("if (o instanceof String s) {"));
		assertThat(body(target, "otherFirst"), containsString("String s = ((String) (o));"));
	}

	@Test
	void castToTypeVariableMatchesOnlyTheTestedType() {
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  void other(Object o, Object p) { if (o instanceof String) { String s = (String) p; System.out.println(s); } }\n"
				+ "  void wider(Object o) { if (o instanceof String) { CharSequence s = (CharSequence) o; System.out.println(s); } }\n"
				+ "  void raw(java.util.List<?> o) { if (o instanceof java.util.ArrayList) { java.util.ArrayList<String> s = (java.util.ArrayList<String>) o; System.out.println(s); } }\n"
				+ "}");

		assertEquals(0, PATTERN_VARIABLE.apply(target).size());
	}

	@Test
	void placeholderArgumentWithCastReplacesTheCastExpression() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "abstract class PatternVariableInCondition<T> {\n"
				+ "  @Placeholder abstract boolean test(T value);\n"
				+ "  @BeforeTemplate boolean before(Object o) { return Templates.<T>isInstance(o) && test((T) o); }\n"
				+ "  @AfterTemplate boolean after(Object o) { return o instanceof T cast && test(cast); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  boolean f(Object o) { return o instanceof String && ((String) o).length() > ((String) o).indexOf(\"x\"); }\n"
				+ "  boolean g(Object o, int cast) { return o instanceof String && ((String) o).isEmpty(); }\n"
				+ "  boolean h(Object o) { return o instanceof String && ((Integer) o) > 1; }\n"
				+ "}");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("(o instanceof String cast) && (cast.length() > cast.indexOf(\"x\"))"));
		assertThat(body(target, "g"), containsString("(o instanceof String cast2) && cast2.isEmpty()"));
		assertThat(body(target, "h"), containsString("((Integer) (o)) > 1"));
	}

	@Test
	void repeatedHolesInsideACaseRepeatTheWholeCase() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class SwitchExpression<S, R> {\n"
				+ "  @BeforeTemplate R before(S selector, @Repeated S label, @Repeated R value, R otherwise) {\n"
				+ "    switch (selector) { case label: return value; default: return otherwise; }\n"
				+ "  }\n"
				+ "  @AfterTemplate R after(S selector, @Repeated S label, @Repeated R value, R otherwise) {\n"
				+ "    return switch (selector) { case label -> value; default -> otherwise; };\n"
				+ "  }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  enum E { X, Y, Z }\n"
				+ "  String three(int c) { switch (c) { case 1: return \"a\"; case 2: return \"b\"; case 3: return \"c\"; default: return \"d\"; } }\n"
				+ "  String constants(E e) { switch (e) { case X: return \"x\"; case Y: return \"y\"; default: return \"z\"; } }\n"
				+ "  String fallthrough(int c) { switch (c) { case 1: case 2: return \"a\"; default: return \"d\"; } }\n"
				+ "}");

		assertEquals(2, rule.apply(target).size());

		assertThat(body(target, "three"), containsString("case 1 ->"));
		assertThat(body(target, "three"), containsString("case 3 ->"));
		assertThat(body(target, "constants"), containsString("return switch (e)"));
		assertThat(body(target, "fallthrough"), containsString("case 1 :"));
	}

	@Test
	void typeVariableBindsThePrimitiveTypeOfADeclaration() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class JoinDeclaration<T> {\n"
				+ "  @BeforeTemplate void before(T value) { T variable; variable = value; }\n"
				+ "  @AfterTemplate void after(T value) { T variable = value; }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  int f(int x) { int r; r = x * 2; return r; }\n"
				+ "  long g(int x) { long r; r = x; return r; }\n"
				+ "}");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("int r = x * 2;"));
		assertThat(body(target, "g"), containsString("long r = x;"));
	}
}
