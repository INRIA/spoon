package spoon.rewrite;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import spoon.Launcher;
import spoon.SpoonException;
import spoon.reflect.code.CtBlock;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtReturn;
import spoon.reflect.declaration.CtClass;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtType;
import spoon.reflect.visitor.filter.TypeFilter;
import spoon.support.compiler.VirtualFile;
import spoon.rewrite.testclasses.StringIsEmptyTemplate;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static spoon.rewrite.RewriteTestSupport.body;
import static spoon.rewrite.RewriteTestSupport.STRING_IS_EMPTY;

class RewriteRuleTest {

	private static final String STRING_IS_EMPTY_ALTERNATIVES = """
			import spoon.rewrite.*;
			class StringIsEmpty {
			  @BeforeTemplate boolean lengthIsZero(String s) { return s.length() == 0; }
			  @BeforeTemplate boolean equalsEmpty(String s) { return s.equals(""); }
			  @AfterTemplate boolean isEmpty(String s) { return s.isEmpty(); }
			}""";

	@Test
	void rewritesEveryBeforeTemplateAlternative() {
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  boolean a(String x) { return x.length() == 0; }
				  boolean b(String y) { return y.equals(""); }
				  boolean c(String z) { return z.length() == 1; }
				}""");

		List<Rewrite> rewrites = RewriteRule.parse(STRING_IS_EMPTY_ALTERNATIVES).apply(target);

		assertEquals(2, rewrites.size());
		assertThat(body(target, "a"), containsString("x.isEmpty()"));
		assertThat(body(target, "b"), containsString("y.isEmpty()"));
		assertThat(body(target, "c"), containsString("z.length() == 1"));
	}

	@Test
	void repeatedHoleMatchesOnlyEqualExpressions() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class SelfEquals {
				  @BeforeTemplate boolean before(Object o) { return o.equals(o); }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  boolean same(Object a) { return a.equals(a); }
				  boolean other(Object a, Object b) { return a.equals(b); }
				}""");

		List<Match> matches = rule.findMatches(target);

		assertEquals(1, matches.size());
		assertEquals("a.equals(a)", matches.get(0).getMatchedElements().get(0).toString());
	}

	@Test
	void holeMatchesOnlyAssignableTypes() {
		Template template = Template.parseExpression("java.util.Objects.isNull(s)", Map.of("s", "CharSequence"));
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  boolean text() { return java.util.Objects.isNull("x"); }
				  boolean number() { return java.util.Objects.isNull(5); }
				}""");

		List<Match> matches = template.findMatches(target);

		assertEquals(1, matches.size());
		assertEquals("\"x\"", matches.get(0).getBindings().get("s").toString());
	}

	@Test
	void castIsPartOfTheStructure() {
		Template template = Template.parseExpression("(String) o", Map.of("o", "Object"));
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  Object plain(Object p) { return p; }
				  String cast(Object p) { return (String) p; }
				}""");

		List<Match> matches = template.findMatches(target);

		assertEquals(1, matches.size());
		assertTrue(matches.get(0).getMatchedElements().get(0).hasParent(target.getMethodsByName("cast").get(0)));
		assertEquals("p", matches.get(0).getBindings().get("o").toString());
	}

	@Test
	void castsOfAfterTemplateAreKept() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class CastToString {
				  @BeforeTemplate String before(Object o) { return String.valueOf(o); }
				  @AfterTemplate String after(Object o) { return (String) o; }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { String f(Object p) { return String.valueOf(p); } }");

		rule.apply(target);

		assertThat(body(target, "f"), containsString("(String) (p)"));
	}

	@Test
	void implicitCodeIsNotMatched() {
		Template template = Template.parseExpression("o", Map.of("o", "Object"));
		CtClass<?> target = Launcher.parseClass("class A { }");

		assertEquals(0, template.findMatches(target).size());
	}

	@Test
	void nestedMatchesAreRewrittenInnerFirst() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Abs {
				  @BeforeTemplate int before(int x) { return Math.abs(x); }
				  @AfterTemplate int after(int x) { return StrictMath.abs(x); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { int f(int n) { return Math.abs(Math.abs(n)); } }");

		List<Rewrite> rewrites = rule.apply(target);

		assertEquals(2, rewrites.size());
		List<CtInvocation<?>> invocations = target.getMethodsByName("f").get(0).getElements(new TypeFilter<>(CtInvocation.class));
		assertEquals(2, invocations.size());
		for (CtInvocation<?> invocation : invocations) {
			assertEquals("java.lang.StrictMath", invocation.getExecutable().getDeclaringType().getQualifiedName());
		}
	}

	@Test
	void generatedCodeHasNoTemplatePositionAndClonesBoundValues() {
		CtClass<?> target = Launcher.parseClass("class A { boolean a(String x) { return x.length() == 0; } }");

		Rewrite rewrite = RewriteRule.parse(STRING_IS_EMPTY_ALTERNATIVES).apply(target).get(0);

		CtInvocation<?> generated = (CtInvocation<?>) rewrite.getReplacement().get(0);
		assertFalse(generated.getPosition().isValidPosition());
		CtElement bound = rewrite.getMatch().getBindings().get("s");
		assertNotSame(bound, generated.getTarget());
		assertEquals(bound, generated.getTarget());
	}

	@Test
	void generatingTwiceDoesNotShareElements() {
		Template template = Template.parseExpression("s.trim()", Map.of("s", "String"));
		CtClass<?> target = Launcher.parseClass("class A { String a(String x) { return x; } }");
		CtExpression<?> value = ((CtReturn<?>) target.getMethodsByName("a").get(0).getBody().getStatement(0)).getReturnedExpression();
		Bindings bindings = Bindings.empty().with("s", value);

		CtElement first = template.generate(target.getFactory(), bindings).get(0);
		CtElement second = template.generate(target.getFactory(), bindings).get(0);

		assertNotSame(first, second);
		assertNotSame(((CtInvocation<?>) first).getTarget(), ((CtInvocation<?>) second).getTarget());
		assertTrue(value.getParent() instanceof CtReturn);
	}

	@Test
	void missingValueForHoleFails() {
		Template template = Template.parseExpression("s.trim()", Map.of("s", "String"));
		CtClass<?> target = Launcher.parseClass("class A { }");

		SpoonException e = assertThrows(SpoonException.class, () -> template.generate(target.getFactory(), Bindings.empty()));

		assertThat(e.getMessage(), containsString("'s'"));
	}

	@Test
	void variablesDeclaredOutsideTheTemplateAreNotHoles() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class ToErr {
				  @BeforeTemplate void before(String x) { System.out.println(x); }
				  @AfterTemplate void after(String x) { System.err.println(x); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { void f() { System.out.println(\"a\"); System.err.println(\"b\"); } }");

		List<Rewrite> rewrites = rule.apply(target);

		assertEquals(1, rewrites.size());
		assertEquals(1, rule.getBeforeTemplates().get(0).getHoles().size());
		assertThat(body(target, "f"), not(containsString("out")));
	}

	@Test
	void rewritesConsecutiveStatements() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class Chain {
				  @BeforeTemplate void before(StringBuilder sb, String a, String b) { sb.append(a); sb.append(b); }
				  @AfterTemplate void after(StringBuilder sb, String a, String b) { sb.append(a).append(b); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { void f(StringBuilder s) { s.append(\"x\"); s.append(\"y\"); s.reverse(); } }");

		List<Rewrite> rewrites = rule.apply(target);

		assertEquals(1, rewrites.size());
		CtBlock<?> body = target.getMethodsByName("f").get(0).getBody();
		assertEquals(2, body.getStatements().size());
		assertThat(body.getStatement(0).toString(), containsString("s.append(\"x\").append(\"y\")"));
	}

	@Test
	void receiverDeclaredInSubtypeMatches() {
		RewriteRule rule = RewriteRule.parse("""
				import spoon.rewrite.*;

				class ListIsEmpty {
				  @BeforeTemplate boolean before(java.util.List<?> l) { return l.size() == 0; }
				  @AfterTemplate boolean after(java.util.List<?> l) { return l.isEmpty(); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(java.util.ArrayList<String> list) { return list.size() == 0; } }");

		assertEquals(1, rule.apply(target).size());
		assertThat(body(target, "f"), containsString("list.isEmpty()"));
	}

	@Test
	void boundExpressionKeepsPrecedence() {
		CtClass<?> target = Launcher.parseClass("class A { boolean f(String a, String b) { return (a + b).length() == 0; } }");

		RewriteRule.parse(STRING_IS_EMPTY_ALTERNATIVES).apply(target);

		assertThat(body(target, "f"), containsString("(a + b).isEmpty()"));
	}

	@Test
	void afterTemplateMustNotUseUndeclaredHoles() {
		SpoonException e = assertThrows(SpoonException.class, () -> RewriteRule.parse("""
				import spoon.rewrite.*;

				class Bad {
				  @BeforeTemplate boolean before(String s) { return s.isEmpty(); }
				  @AfterTemplate boolean after(String s, String t) { return t.isEmpty(); }
				}"""));

		assertThat(e.getMessage(), containsString("'t'"));
	}

	@Test
	void holesCannotBeAssigned() {
		assertThrows(SpoonException.class, () -> Template.parseStatements("x = 1;", Map.of("x", "int")));
	}

	@Test
	void programmaticConditionRestrictsTheRule() {
		RewriteRule rule = RewriteRule.parse(STRING_IS_EMPTY_ALTERNATIVES).where("s", e -> !(e instanceof CtInvocation));
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  boolean a(String x) { return x.length() == 0; }
				  boolean b(String x) { return x.trim().length() == 0; }
				}""");

		assertEquals(1, rule.apply(target).size());
		assertThat(body(target, "b"), containsString("x.trim().length() == 0"));
	}

	@Test
	void anyOfIsRejectedInAfterTemplates() {
		assertThrows(SpoonException.class, () -> RewriteRule.parse("""
				import spoon.rewrite.*;

				class Bad {
				  @BeforeTemplate boolean before(String s) { return s.isEmpty(); }
				  @AfterTemplate boolean after(String s) { return Templates.anyOf(s.isEmpty(), s.isBlank()); }
				}"""));
	}

	@Test
	void processorAppliesRulesToTheModel() {
		Launcher launcher = new Launcher();
		launcher.addInputResource("src/test/java/spoon/rewrite/testclasses/StringIsEmptyUser.java");
		launcher.buildModel();
		RewriteProcessor processor = new RewriteProcessor(List.of(RewriteRule.parse(STRING_IS_EMPTY_ALTERNATIVES)));
		launcher.addProcessor(processor);

		launcher.process();

		assertEquals(1, processor.getRewrites().size());
		assertThat(launcher.getFactory().Type().get("spoon.rewrite.testclasses.StringIsEmptyUser").toString(), containsString("name.isEmpty()"));
	}

	@Test
	void templateClassInTheModelIsNotRewritten() {
		Launcher launcher = new Launcher();
		launcher.addInputResource("src/test/java/spoon/rewrite/testclasses/StringIsEmptyTemplate.java");
		launcher.addInputResource("src/test/java/spoon/rewrite/testclasses/StringIsEmptyUser.java");
		launcher.buildModel();
		CtType<?> templateType = launcher.getFactory().Type().get(StringIsEmptyTemplate.class);

		List<Rewrite> rewrites = RewriteRule.of(templateType).apply(launcher.getModel().getRootPackage());

		assertEquals(1, rewrites.size());
		CtMethod<?> before = templateType.getMethodsByName("lengthIsZero").get(0);
		assertThat(before.getBody().toString(), containsString("s.length() == 0"));
	}

	private static final RewriteRule SELF_EQUALS = RewriteRule.parse("""
			import spoon.rewrite.*;

			class SelfEquals {
			  @BeforeTemplate boolean before(Object o) { return o.equals(o); }
			}""");

	@Test
	void rulesAreReadFromNestedClassesAtAnyDepth() {
		CtType<?> type = Launcher.parseClass("""
				import spoon.rewrite.*;
				class Rules {
				  static class IsEmpty {
				    @BeforeTemplate boolean before(String s) { return s.length() == 0; }
				    @AfterTemplate boolean after(String s) { return s.isEmpty(); }
				  }
				  static class Group {
				    static class SelfEquals {
				      @BeforeTemplate boolean before(Object o) { return o.equals(o); }
				    }
				  }
				}""");
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  boolean f(String x) { return x.length() == 0; }
				  boolean g(Object y) { return y.equals(y); }
				}""");

		RewriteRules rules = RewriteRules.of(type);
		List<Match> matches = rules.findMatches(target);

		assertEquals(List.of("Rules$IsEmpty", "Rules$Group$SelfEquals"), rules.getRules().stream().map(RewriteRule::getName).collect(Collectors.toList()));
		assertEquals(2, matches.size());
		assertSame(rules.getRules().get(0), matches.get(0).getRule().orElseThrow());
		assertSame(rules.getRules().get(1), matches.get(1).getRule().orElseThrow());
	}

	@Test
	void classWithoutRuleIsRejected() {
		CtType<?> type = Launcher.parseClass("class Empty { static class Inner { void f() { } } }");

		SpoonException exception = assertThrows(SpoonException.class, () -> RewriteRules.of(type));

		assertThat(exception.getMessage(), containsString("declares no rule"));
	}

	@Test
	void descriptionIsTheFirstJavadocSentenceWithoutInlineTags() {
		RewriteRule documented = RewriteRule.parse("""
				import spoon.rewrite.*;

				/**
				 * Replaces {@code s.length() == 0} by {@link String#isEmpty()}.
				 * More details.
				 */
				class Documented {
				  @BeforeTemplate boolean before(String s) { return s.length() == 0; }
				  @AfterTemplate boolean after(String s) { return s.isEmpty(); }
				}""");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(String x) { return x.length() == 0; } }");

		Finding documentedFinding = RewriteRules.of(List.of(documented)).analyze(target).get(0);
		Finding undocumentedFinding = RewriteRules.of(List.of(STRING_IS_EMPTY)).analyze(target).get(0);

		assertEquals("Replaces s.length() == 0 by String#isEmpty().", documented.getDescription().orElseThrow());
		assertEquals("Replaces s.length() == 0 by String#isEmpty().", documentedFinding.getMessage());
		assertFalse(STRING_IS_EMPTY.getDescription().isPresent());
		assertEquals("IsEmpty", undocumentedFinding.getMessage());
	}

	@Test
	void findingPositionIsThePositionOfTheFirstMatchedElement() {
		CtClass<?> target = Launcher.parseClass("""
				class A {
				  boolean f(String x) { return x.length() == 0; }
				}""");

		Finding finding = RewriteRules.of(List.of(STRING_IS_EMPTY)).analyze(target).get(0);

		assertSame(finding.getMatchedElements().get(0).getPosition(), finding.getPosition());
		assertEquals(2, finding.getPosition().getLine());
	}

	@Test
	void ruleExposesItsTemplateClassAndAfterTemplate() {
		assertEquals("IsEmpty", STRING_IS_EMPTY.getTemplateType().getSimpleName());
		assertEquals("after", STRING_IS_EMPTY.getAfterTemplate().orElseThrow().getTemplateMethod().getSimpleName());
		assertFalse(SELF_EQUALS.getAfterTemplate().isPresent());
	}

	@Test
	void applyingARuleWithoutAfterTemplateIsRejected() {
		CtClass<?> target = Launcher.parseClass("class A { boolean f(Object y) { return y.equals(y); } }");

		assertThrows(SpoonException.class, () -> SELF_EQUALS.apply(target));
	}

	@Test
	void processorUsesTheGivenStrategy() {
		RewriteRule notEmpty = RewriteRule.parse("""
				import spoon.rewrite.*;

				class NotEmpty {
				  @BeforeTemplate boolean before(String s) { return !(s.length() == 0); }
				  @AfterTemplate boolean after(String s) { return s.length() > 0; }
				}""");
		Launcher launcher = new Launcher();
		launcher.addInputResource(new VirtualFile("class A { boolean f(String x) { return !(x.length() == 0); } }", "A.java"));
		launcher.buildModel();
		RewriteProcessor processor = new RewriteProcessor(List.of(STRING_IS_EMPTY, notEmpty), RewriteRules.Strategy.LARGEST_MATCH);
		launcher.addProcessor(processor);

		launcher.process();

		assertEquals(1, processor.getRewrites().size());
		assertThat(launcher.getFactory().Type().get("A").toString(), containsString("x.length() > 0"));
	}
}
