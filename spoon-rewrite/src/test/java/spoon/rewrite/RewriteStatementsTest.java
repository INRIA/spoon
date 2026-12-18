package spoon.rewrite;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static spoon.rewrite.RewriteTestSupport.body;

class RewriteStatementsTest {

	private static final RewriteRule PATTERN_VARIABLE = RewriteRule.parse("""
			import spoon.rewrite.*;

			abstract class PatternVariable<T> {
			  @Placeholder abstract void body(@MayOptionallyUse T value);
			  @BeforeTemplate void before(Object o) { if (Templates.<T>isInstance(o)) { T cast = (T) o; body(cast); } }
			  @AfterTemplate void after(Object o) { if (o instanceof T cast) { body(cast); } }
			}""");

	@Test
	void voidPlaceholderMatchesAnyNumberOfStatements() {
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  void many(Object o) { if (o instanceof String) { String s = (String) o; int n = s.length(); if (n > 2) { return; } System.out.println(s + n); } }
				  void none(Object o) { if (o instanceof String) { String s = (String) o; } }
				  void otherFirst(Object o) { if (o instanceof String) { System.out.println(o); String s = (String) o; } }
				}""");

		assertEquals(2, PATTERN_VARIABLE.apply(target).size());

		assertThat(body(target, "many"), containsString("if (o instanceof String s) {"));
		assertThat(body(target, "many"), containsString("System.out.println(s + n);"));
		assertThat(body(target, "none"), containsString("if (o instanceof String s) {"));
		assertThat(body(target, "otherFirst"), containsString("String s = ((String) (o));"));
	}

	@Test
	void castToTypeVariableMatchesOnlyTheTestedType() {
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  void other(Object o, Object p) { if (o instanceof String) { String s = (String) p; System.out.println(s); } }
				  void wider(Object o) { if (o instanceof String) { CharSequence s = (CharSequence) o; System.out.println(s); } }
				  void raw(java.util.List<?> o) { if (o instanceof java.util.ArrayList) { java.util.ArrayList<String> s = (java.util.ArrayList<String>) o; System.out.println(s); } }
				}""");

		assertEquals(0, PATTERN_VARIABLE.apply(target).size());
	}

	@Test
	void placeholderArgumentWithCastReplacesTheCastExpression() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class PatternVariableInCondition<T> {
				  @Placeholder abstract boolean test(T value);
				  @BeforeTemplate boolean before(Object o) { return Templates.<T>isInstance(o) && test((T) o); }
				  @AfterTemplate boolean after(Object o) { return o instanceof T cast && test(cast); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  boolean f(Object o) { return o instanceof String && ((String) o).length() > ((String) o).indexOf("x"); }
				  boolean g(Object o, int cast) { return o instanceof String && ((String) o).isEmpty(); }
				  boolean h(Object o) { return o instanceof String && ((Integer) o) > 1; }
				}""");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("(o instanceof String cast) && (cast.length() > cast.indexOf(\"x\"))"));
		assertThat(body(target, "g"), containsString("(o instanceof String cast2) && cast2.isEmpty()"));
		assertThat(body(target, "h"), containsString("((Integer) (o)) > 1"));
	}

	@Test
	void repeatedHolesInsideACaseRepeatTheWholeCase() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class SwitchExpression<S, R> {
				  @BeforeTemplate R before(S selector, @Repeated S label, @Repeated R value, R otherwise) {
				    switch (selector) { case label: return value; default: return otherwise; }
				  }
				  @AfterTemplate R after(S selector, @Repeated S label, @Repeated R value, R otherwise) {
				    return switch (selector) { case label -> value; default -> otherwise; };
				  }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  enum E { X, Y, Z }
				  String three(int c) { switch (c) { case 1: return "a"; case 2: return "b"; case 3: return "c"; default: return "d"; } }
				  String constants(E e) { switch (e) { case X: return "x"; case Y: return "y"; default: return "z"; } }
				  String fallthrough(int c) { switch (c) { case 1: case 2: return "a"; default: return "d"; } }
				}""");

		assertEquals(2, rule.apply(target).size());

		assertThat(body(target, "three"), containsString("case 1 ->"));
		assertThat(body(target, "three"), containsString("case 3 ->"));
		assertThat(body(target, "constants"), containsString("return switch (e)"));
		assertThat(body(target, "fallthrough"), containsString("case 1 :"));
	}

	@Test
	void typeVariableBindsThePrimitiveTypeOfADeclaration() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class JoinDeclaration<T> {
				  @BeforeTemplate void before(T value) { T variable; variable = value; }
				  @AfterTemplate void after(T value) { T variable = value; }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  int f(int x) { int r; r = x * 2; return r; }
				  long g(int x) { long r; r = x; return r; }
				}""");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("int r = x * 2;"));
		assertThat(body(target, "g"), containsString("long r = x;"));
	}
}
