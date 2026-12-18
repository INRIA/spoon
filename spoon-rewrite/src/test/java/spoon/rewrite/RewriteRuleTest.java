package spoon.rewrite;

import java.util.List;
import java.util.Map;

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
import spoon.rewrite.Bindings;
import spoon.rewrite.Match;
import spoon.rewrite.Rewrite;
import spoon.rewrite.RewriteProcessor;
import spoon.rewrite.RewriteRule;
import spoon.rewrite.Template;
import spoon.rewrite.testclasses.StringIsEmptyTemplate;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewriteRuleTest {

	private static final String STRING_IS_EMPTY = "import spoon.rewrite.*;\n"
			+ "class StringIsEmpty {\n"
			+ "  @BeforeTemplate boolean lengthIsZero(String s) { return s.length() == 0; }\n"
			+ "  @BeforeTemplate boolean equalsEmpty(String s) { return s.equals(\"\"); }\n"
			+ "  @AfterTemplate boolean isEmpty(String s) { return s.isEmpty(); }\n"
			+ "}";

	private static String body(CtClass<?> type, String method) {
		return type.getMethodsByName(method).get(0).getBody().toString();
	}

	@Test
	void rewritesEveryBeforeTemplateAlternative() {
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  boolean a(String x) { return x.length() == 0; }\n"
				+ "  boolean b(String y) { return y.equals(\"\"); }\n"
				+ "  boolean c(String z) { return z.length() == 1; }\n"
				+ "}");

		List<Rewrite> rewrites = RewriteRule.parse(STRING_IS_EMPTY).apply(target);

		assertEquals(2, rewrites.size());
		assertThat(body(target, "a"), containsString("x.isEmpty()"));
		assertThat(body(target, "b"), containsString("y.isEmpty()"));
		assertThat(body(target, "c"), containsString("z.length() == 1"));
	}

	@Test
	void repeatedHoleMatchesOnlyEqualExpressions() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class SelfEquals {\n"
				+ "  @BeforeTemplate boolean before(Object o) { return o.equals(o); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  boolean same(Object a) { return a.equals(a); }\n"
				+ "  boolean other(Object a, Object b) { return a.equals(b); }\n"
				+ "}");

		List<Match> matches = rule.findMatches(target);

		assertEquals(1, matches.size());
		assertEquals("a.equals(a)", matches.get(0).getMatchedElements().get(0).toString());
	}

	@Test
	void holeMatchesOnlyAssignableTypes() {
		Template template = Template.parseExpression("java.util.Objects.isNull(s)", Map.of("s", "CharSequence"));
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  boolean text() { return java.util.Objects.isNull(\"x\"); }\n"
				+ "  boolean number() { return java.util.Objects.isNull(5); }\n"
				+ "}");

		List<Match> matches = template.findMatches(target);

		assertEquals(1, matches.size());
		assertEquals("\"x\"", matches.get(0).getBindings().get("s").toString());
	}

	@Test
	void castIsPartOfTheStructure() {
		Template template = Template.parseExpression("(String) o", Map.of("o", "Object"));
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  Object plain(Object p) { return p; }\n"
				+ "  String cast(Object p) { return (String) p; }\n"
				+ "}");

		List<Match> matches = template.findMatches(target);

		assertEquals(1, matches.size());
		assertTrue(matches.get(0).getMatchedElements().get(0).hasParent(target.getMethodsByName("cast").get(0)));
		assertEquals("p", matches.get(0).getBindings().get("o").toString());
	}

	@Test
	void castsOfAfterTemplateAreKept() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class CastToString {\n"
				+ "  @BeforeTemplate String before(Object o) { return String.valueOf(o); }\n"
				+ "  @AfterTemplate String after(Object o) { return (String) o; }\n"
				+ "}");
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
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Abs {\n"
				+ "  @BeforeTemplate int before(int x) { return Math.abs(x); }\n"
				+ "  @AfterTemplate int after(int x) { return StrictMath.abs(x); }\n"
				+ "}");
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

		Rewrite rewrite = RewriteRule.parse(STRING_IS_EMPTY).apply(target).get(0);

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
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class ToErr {\n"
				+ "  @BeforeTemplate void before(String x) { System.out.println(x); }\n"
				+ "  @AfterTemplate void after(String x) { System.err.println(x); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { void f() { System.out.println(\"a\"); System.err.println(\"b\"); } }");

		List<Rewrite> rewrites = rule.apply(target);

		assertEquals(1, rewrites.size());
		assertEquals(1, rule.getBeforeTemplates().get(0).getHoles().size());
		assertThat(body(target, "f"), not(containsString("out")));
	}

	@Test
	void rewritesConsecutiveStatements() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Chain {\n"
				+ "  @BeforeTemplate void before(StringBuilder sb, String a, String b) { sb.append(a); sb.append(b); }\n"
				+ "  @AfterTemplate void after(StringBuilder sb, String a, String b) { sb.append(a).append(b); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { void f(StringBuilder s) { s.append(\"x\"); s.append(\"y\"); s.reverse(); } }");

		List<Rewrite> rewrites = rule.apply(target);

		assertEquals(1, rewrites.size());
		CtBlock<?> body = target.getMethodsByName("f").get(0).getBody();
		assertEquals(2, body.getStatements().size());
		assertThat(body.getStatement(0).toString(), containsString("s.append(\"x\").append(\"y\")"));
	}

	@Test
	void receiverDeclaredInSubtypeMatches() {
		RewriteRule rule = RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class ListIsEmpty {\n"
				+ "  @BeforeTemplate boolean before(java.util.List<?> l) { return l.size() == 0; }\n"
				+ "  @AfterTemplate boolean after(java.util.List<?> l) { return l.isEmpty(); }\n"
				+ "}");
		CtClass<?> target = Launcher.parseClass("class A { boolean f(java.util.ArrayList<String> list) { return list.size() == 0; } }");

		assertEquals(1, rule.apply(target).size());
		assertThat(body(target, "f"), containsString("list.isEmpty()"));
	}

	@Test
	void boundExpressionKeepsPrecedence() {
		CtClass<?> target = Launcher.parseClass("class A { boolean f(String a, String b) { return (a + b).length() == 0; } }");

		RewriteRule.parse(STRING_IS_EMPTY).apply(target);

		assertThat(body(target, "f"), containsString("(a + b).isEmpty()"));
	}

	@Test
	void afterTemplateMustNotUseUndeclaredHoles() {
		SpoonException e = assertThrows(SpoonException.class, () -> RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Bad {\n"
				+ "  @BeforeTemplate boolean before(String s) { return s.isEmpty(); }\n"
				+ "  @AfterTemplate boolean after(String s, String t) { return t.isEmpty(); }\n"
				+ "}"));

		assertThat(e.getMessage(), containsString("'t'"));
	}

	@Test
	void holesCannotBeAssigned() {
		assertThrows(SpoonException.class, () -> Template.parseStatements("x = 1;", Map.of("x", "int")));
	}

	@Test
	void programmaticConditionRestrictsTheRule() {
		RewriteRule rule = RewriteRule.parse(STRING_IS_EMPTY).where("s", e -> !(e instanceof CtInvocation));
		CtClass<?> target = Launcher.parseClass("class A {\n"
				+ "  boolean a(String x) { return x.length() == 0; }\n"
				+ "  boolean b(String x) { return x.trim().length() == 0; }\n"
				+ "}");

		assertEquals(1, rule.apply(target).size());
		assertThat(body(target, "b"), containsString("x.trim().length() == 0"));
	}

	@Test
	void anyOfIsRejectedInAfterTemplates() {
		assertThrows(SpoonException.class, () -> RewriteRule.parse("import spoon.rewrite.*;\n"
				+ "class Bad {\n"
				+ "  @BeforeTemplate boolean before(String s) { return s.isEmpty(); }\n"
				+ "  @AfterTemplate boolean after(String s) { return Templates.anyOf(s.isEmpty(), s.isBlank()); }\n"
				+ "}"));
	}

	@Test
	void processorAppliesRulesToTheModel() {
		Launcher launcher = new Launcher();
		launcher.addInputResource("src/test/java/spoon/rewrite/testclasses/StringIsEmptyUser.java");
		launcher.buildModel();
		RewriteProcessor processor = new RewriteProcessor(List.of(RewriteRule.parse(STRING_IS_EMPTY)));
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
}
