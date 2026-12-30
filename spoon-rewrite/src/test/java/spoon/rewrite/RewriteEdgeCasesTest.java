package spoon.rewrite;

import java.util.List;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static spoon.rewrite.RewriteTestSupport.body;

class RewriteEdgeCasesTest {

	@Test
	void statementsWithEscapingJumpsAreNotMovedIntoALambda() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class Deferred {
				  @Placeholder abstract void body();
				  @BeforeTemplate void before() { if (true) { body(); } }
				  @AfterTemplate void after() { Runnable task = () -> { body(); }; task.run(); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  int f(int x) { if (true) { if (x > 0) { return 1; } System.out.println(x); } return 0; }
				  void g(int x) { for (int i = 0; i < x; i++) { if (true) { if (i > 2) { break; } System.out.println(i); } } }
				  void h(int x) { if (true) { for (int i = 0; i < x; i++) { if (i > 2) { break; } } System.out.println(x); } }
				}""");

		rule.apply(target);

		assertFalse(body(target, "f").contains("task"), body(target, "f"));
		assertFalse(body(target, "g").contains("task"), body(target, "g"));
		assertTrue(body(target, "h").contains("task"), body(target, "h"));
	}

	@Test
	void topLevelPlaceholderMatchesTheRestOfTheBlock() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class GcLast {
				  @Placeholder abstract void body();
				  @BeforeTemplate void before() { System.gc(); body(); }
				  @AfterTemplate void after() { body(); System.gc(); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { void f() { int a = 1; System.gc(); a++; System.out.println(a); } }");

		rule.apply(target);

		String f = body(target, "f");
		assertTrue(f.indexOf("System.gc()") > f.indexOf("println"), f);
	}

	@Test
	void declarationsUsedAfterTheMatchAreNotMovedIntoABlock() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class Guarded {
				  @Placeholder abstract void body();
				  @BeforeTemplate void before() { System.gc(); body(); Thread.yield(); }
				  @AfterTemplate void after() { if (true) { body(); } System.gc(); Thread.yield(); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  void f() { System.gc(); int y = 1; Thread.yield(); System.out.println(y); }
				  void g() { System.gc(); int y = 1; System.out.println(y); Thread.yield(); }
				}""");

		rule.apply(target);

		assertFalse(body(target, "f").contains("if (true)"), body(target, "f"));
		assertTrue(body(target, "g").contains("if (true)"), body(target, "g"));
	}

	private static final RewriteRule REDUNDANT_ELSE = RewriteRule.parse("""
			import spoon.rewrite.*;

			abstract class RedundantElse {
			  @Placeholder abstract void then();
			  @Placeholder abstract void otherwise();
			  @BeforeTemplate void before(boolean c) { if (c) { then(); return; } else { otherwise(); } }
			  @AfterTemplate void after(boolean c) { if (c) { then(); return; } otherwise(); }
			}""");

	@Test
	void hoistedDeclarationMayNotShadowAFieldUsedLater() {
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  int y;
				  void f(boolean c) { if (c) { return; } else { int y = 1; System.out.println(y); } System.out.println(y); }
				}""");

		assertEquals(0, REDUNDANT_ELSE.apply(target).size());
	}

	@Test
	void hoistedDeclarationMayReuseANameOfAClosedScope() {
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  void f(boolean c) { for (int i = 0; i < 1; i++) { int y = 0; } if (c) { return; } else { int y = 1; System.out.println(y); } }
				}""");

		assertEquals(1, REDUNDANT_ELSE.apply(target).size());
	}

	@Test
	void genericThrowsClauseIsChecked() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Required {
				  @BeforeTemplate String before(String s) { return s.trim(); }
				  @AfterTemplate String after(String s) throws java.io.IOException { return java.util.Optional.ofNullable(s).orElseThrow(java.io.IOException::new).trim(); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  String f(String s) { return s.trim(); }
				  String g(String s) throws java.io.IOException { return s.trim(); }
				}""");

		rule.apply(target);

		assertFalse(body(target, "f").contains("orElseThrow"), body(target, "f"));
		assertTrue(body(target, "g").contains("orElseThrow"), body(target, "g"));
	}

	@Test
	void exceptionCaughtInsideTheReplacementIsNotAdded() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Quiet {
				  @BeforeTemplate void before(java.io.Closeable c) { System.out.println(c); }
				  @AfterTemplate void after(java.io.Closeable c) { try { c.close(); } catch (java.io.IOException e) { System.out.println(c); } }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { void f(java.io.Closeable c) { System.out.println(c); } }");

		assertEquals(1, rule.apply(target).size());
	}

	@Test
	void repeatedCasesMayDeclareVariables() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class SwitchExpression<S> {
				  @BeforeTemplate String before(S selector, @Repeated S label, @Repeated String value, String otherwise) {
				    switch (selector) { case label: String text = value; return text.trim(); default: return otherwise; }
				  }
				  @AfterTemplate String after(S selector, @Repeated S label, @Repeated String value, String otherwise) {
				    return switch (selector) { case label -> { String text = value; yield text.trim(); } default -> otherwise; };
				  }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  String f(int c) { switch (c) { case 1: String a = " a"; return a.trim(); case 2: String b = " b"; return b.trim(); default: return ""; } }
				}""");

		assertEquals(1, rule.apply(target).size());
		String f = body(target, "f");
		assertTrue(f.contains("String a =") && f.contains("String b ="), f);
	}

	@Test
	void unresolvedHoleTypeDoesNotMatchEverything() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Widget {
				  @BeforeTemplate boolean before(com.acme.Widget w) { return w.isEmpty(); }
				  @AfterTemplate boolean after(com.acme.Widget w) { return w.isBlank(); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(String s) { return s.isEmpty(); } boolean g(com.acme.Widget w) { return w.isEmpty(); } boolean h(com.other.Gadget w) { return w.isEmpty(); } }");

		assertEquals(1, rule.findMatches(target).size());
	}

	@Test
	void conditionsApplyToEveryVarargsItem() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Formatted {
				  @BeforeTemplate String before(String format, @Repeated Object args) { return String.format(format, Templates.asVarargs(args)); }
				  @AfterTemplate String after(String format, @Repeated Object args) { return format.formatted(Templates.asVarargs(args)); }
				}""").where("args", e -> e instanceof spoon.reflect.code.CtLiteral);
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  String f() { return String.format("%d %d", 1, 2); }
				  String g(int b) { return String.format("%d %d", 1, b); }
				}""");

		rule.apply(target);

		assertTrue(body(target, "f").contains("formatted"), body(target, "f"));
		assertFalse(body(target, "g").contains("formatted"), body(target, "g"));
	}

	@Test
	void swappedBranchesCanBeSwitchedOff() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class IfNegated {
				  @Placeholder abstract void then();
				  @Placeholder abstract void otherwise();
				  @BeforeTemplate(matchSwappedBranches = false) void before(boolean c) { if (!c) { then(); } else { otherwise(); } }
				  @AfterTemplate void after(boolean c) { if (c) { otherwise(); } else { then(); } }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  void f(boolean x) { if (!x) { System.out.println(1); } else { System.out.println(2); } }
				  void g(boolean x) { if (x) { System.out.println(1); } else { System.out.println(2); } }
				}""");

		assertEquals(1, rule.apply(target).size());
		assertTrue(body(target, "f").contains("if (x)"), body(target, "f"));
		assertTrue(body(target, "g").contains("if (x)"), body(target, "g"));
	}

	@Test
	void statementPlaceholderMayUseAHoleBoundByALaterStatement() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				abstract class LogThenPrint {
				  @Placeholder abstract void log(String value);
				  @BeforeTemplate void before(String s) { log(s); System.out.println(s.length()); }
				  @AfterTemplate void after(String s) { System.out.println(s.length()); log(s); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { void f(String t) { System.err.println(t); System.out.println(t.length()); } }");

		assertEquals(1, rule.findMatches(target).size());
	}
}
