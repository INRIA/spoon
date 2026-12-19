package spoon.rewrite.testclasses.examples;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class RedundantTrueComparison {
	@BeforeTemplate
	boolean equalsTrue(boolean value) {
		return value == true;
	}

	@BeforeTemplate
	boolean trueEquals(boolean value) {
		return true == value;
	}

	@BeforeTemplate
	boolean conditional(boolean value) {
		return value ? true : false;
	}

	@AfterTemplate
	boolean value(boolean value) {
		return value;
	}
}
