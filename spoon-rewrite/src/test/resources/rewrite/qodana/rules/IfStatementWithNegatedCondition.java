package spoon.rewrite.qodana.rules;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Placeholder;

public abstract class IfStatementWithNegatedCondition {
	@Placeholder
	abstract void then();

	@Placeholder
	abstract void otherwise();

	@BeforeTemplate(matchSwappedBranches = false)
	void negated(boolean condition) {
		if (!condition) {
			then();
		} else {
			otherwise();
		}
	}

	@AfterTemplate
	void positive(boolean condition) {
		if (condition) {
			otherwise();
		} else {
			then();
		}
	}
}
