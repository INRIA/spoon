package spoon.rewrite.qodana.matchers;

import spoon.reflect.code.*;
import spoon.reflect.reference.CtArrayTypeReference;
import spoon.rewrite.HoleMatcher;

public class IsLiteral implements HoleMatcher {
	@Override
	public boolean matches(CtExpression<?> e) {
		return e instanceof CtLiteral || e instanceof CtUnaryOperator && ((CtUnaryOperator<?>) e).getOperand() instanceof CtLiteral;
	}
}
