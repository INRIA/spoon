package spoon.rewrite.testclasses.examples;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class ToStringNullSafe {
	@BeforeTemplate
	void toStringThenPrint(Object value) {
		String text = value.toString();
		System.out.println(text);
	}

	@AfterTemplate
	void valueOfThenPrint(Object value) {
		String text = String.valueOf(value);
		System.out.println(text);
	}
}
