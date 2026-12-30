package spoon.rewrite.qodana.matchers;

import spoon.reflect.code.*;
import spoon.reflect.reference.CtArrayTypeReference;
import spoon.rewrite.HoleMatcher;

public class IsPrimitive implements HoleMatcher {
	@Override
	public boolean matches(CtExpression<?> e) {
		return e.getType() != null && e.getType().isPrimitive();
	}
}
