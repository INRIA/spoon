package spoon.rewrite.testclasses.examples;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class ParseInt {
	@BeforeTemplate
	int valueOfThenUnbox(String text) {
		return Integer.valueOf(text).intValue();
	}

	@BeforeTemplate
	int newIntegerThenUnbox(String text) {
		return new Integer(text).intValue();
	}

	@AfterTemplate
	int parseInt(String text) {
		return Integer.parseInt(text);
	}
}
