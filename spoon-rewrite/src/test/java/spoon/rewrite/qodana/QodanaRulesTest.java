package spoon.rewrite.qodana;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import spoon.Launcher;
import spoon.reflect.declaration.CtClass;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtType;
import spoon.rewrite.Finding;
import spoon.rewrite.Rewrite;
import spoon.rewrite.RewriteRule;
import spoon.rewrite.RewriteRules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QodanaRulesTest {

	private static final String DIR = "src/test/resources/rewrite/qodana/";
	private static final String RULES_PACKAGE = "spoon.rewrite.qodana.rules";
	private static final String TARGET = "spoon.rewrite.qodana.sample.Target";

	private static Launcher model() {
		Launcher launcher = new Launcher();
		launcher.addInputResource(DIR + "rules");
		launcher.addInputResource(DIR + "sample");
		launcher.addInputResource("src/test/java/spoon/rewrite/qodana/matchers");
		launcher.getEnvironment().setComplianceLevel(21);
		launcher.getEnvironment().setNoClasspath(true);
		launcher.buildModel();
		return launcher;
	}

	private static List<CtType<?>> ruleTypes(Launcher launcher) {
		return launcher.getModel().getAllTypes().stream()
				.filter(type -> RULES_PACKAGE.equals(type.getPackage().getQualifiedName()))
				.sorted(Comparator.comparing(CtType::getSimpleName))
				.collect(Collectors.toList());
	}

	private static String oneLine(CtElement element) {
		return element.toString().replaceAll("\\s+", " ");
	}

	private static String describe(Finding finding) {
		CtMethod<?> method = finding.getMatchedElements().get(0).getParent(CtMethod.class);
		String matched = finding.getMatchedElements().stream().map(QodanaRulesTest::oneLine).collect(Collectors.joining(" "));
		String replacement = finding.getReplacement()
				.map(elements -> elements.stream().map(QodanaRulesTest::oneLine).collect(Collectors.joining(" ")))
				.orElse("(check only)");
		return method.getSimpleName() + " | " + matched + " ==> " + replacement;
	}

	@Test
	void everyRuleFindsExactlyTheExpectedCode() throws IOException {
		Launcher launcher = model();
		CtClass<?> target = launcher.getFactory().Class().get(TARGET);
		StringBuilder actual = new StringBuilder();
		for (CtType<?> type : ruleTypes(launcher)) {
			actual.append("### ").append(type.getSimpleName()).append('\n');
			for (Finding finding : RewriteRules.of(List.of(RewriteRule.of(type))).analyze(target)) {
				actual.append(describe(finding)).append('\n');
			}
		}
		Files.writeString(Path.of("target", "qodana-findings-actual.txt"), actual);
		String expected = Files.readString(Path.of(DIR + "expected-findings.txt")).replace("\r\n", "\n");
		assertEquals(expected, actual.toString());
	}

	@Test
	void applyingAllRulesKeepsTheTargetCompilable(@TempDir Path out) throws IOException {
		Launcher launcher = model();
		CtClass<?> target = launcher.getFactory().Class().get(TARGET);
		List<RewriteRule> rules = ruleTypes(launcher).stream().map(RewriteRule::of).collect(Collectors.toList());

		List<Rewrite> rewrites = RewriteRules.of(rules).apply(target, RewriteRules.Strategy.LARGEST_MATCH);

		assertTrue(rewrites.size() > 50, "only " + rewrites.size() + " rewrites");
		Path source = out.resolve("Target.java");
		Files.writeString(source, target.getPosition().getCompilationUnit().prettyprint());
		JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
		int result = javac.run(null, null, null, "-proc:none", "-nowarn", "-d", out.resolve("classes").toString(), source.toString());
		assertEquals(0, result, () -> "rewritten target does not compile:\n" + target);
	}
}
