package spoon.rewrite.testclasses.examples;

import java.util.Objects;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class NullCheckToRequireNonNull {
	@BeforeTemplate
	void ifNullThrow(Object value, String message) {
		if (value == null) {
			throw new NullPointerException(message);
		}
	}

	@BeforeTemplate
	void nullOnTheLeft(Object value, String message) {
		if (null == value) {
			throw new NullPointerException(message);
		}
	}

	@AfterTemplate
	void requireNonNull(Object value, String message) {
		Objects.requireNonNull(value, message);
	}
}
