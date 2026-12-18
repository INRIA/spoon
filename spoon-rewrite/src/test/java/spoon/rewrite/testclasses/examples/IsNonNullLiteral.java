package spoon.rewrite.testclasses.examples;

import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtLiteral;
import spoon.rewrite.HoleMatcher;

public class IsNonNullLiteral implements HoleMatcher {
	@Override
	public boolean matches(CtExpression<?> expression) {
		return expression instanceof CtLiteral && ((CtLiteral<?>) expression).getValue() != null;
	}
}
