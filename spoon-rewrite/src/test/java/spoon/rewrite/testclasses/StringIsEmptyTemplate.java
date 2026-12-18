package spoon.rewrite.testclasses;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class StringIsEmptyTemplate {
	@BeforeTemplate
	boolean lengthIsZero(String s) {
		return s.length() == 0;
	}

	@BeforeTemplate
	boolean equalsEmpty(String s) {
		return s.equals("");
	}

	@AfterTemplate
	boolean isEmpty(String s) {
		return s.isEmpty();
	}
}
