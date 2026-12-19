package spoon.rewrite.testclasses.examples;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class SimplifyBooleanReturn {
	@BeforeTemplate
	boolean ifElse(boolean condition) {
		if (condition) {
			return true;
		} else {
			return false;
		}
	}

	@BeforeTemplate
	boolean ifThenReturn(boolean condition) {
		if (condition) {
			return true;
		}
		return false;
	}

	@AfterTemplate
	boolean returnCondition(boolean condition) {
		return condition;
	}
}
