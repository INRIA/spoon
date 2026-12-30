package spoon.rewrite.testclasses.examples;

import java.util.Objects;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Matches;
import spoon.rewrite.qodana.matchers.IsNonNullLiteral;

public class ConstantFirstEquals {
	@BeforeTemplate
	boolean objectsEquals(@Matches(IsNonNullLiteral.class) String constant, Object value) {
		return Objects.equals(constant, value);
	}

	@AfterTemplate
	boolean constantEquals(String constant, Object value) {
		return constant.equals(value);
	}
}
