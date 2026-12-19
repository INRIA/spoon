package spoon.rewrite.qodana.matchers;

import spoon.reflect.code.*;
import spoon.reflect.reference.CtArrayTypeReference;
import spoon.rewrite.HoleMatcher;

public class IsSideEffectFree implements HoleMatcher {
	@Override
	public boolean matches(CtExpression<?> e) {
		return e.filterChildren(c -> c instanceof CtAbstractInvocation || c instanceof CtAssignment
				|| c instanceof CtUnaryOperator && isIncrement(((CtUnaryOperator<?>) c).getKind())
				|| c instanceof CtLambda || c instanceof CtSwitchExpression).first() == null;
	}

	private static boolean isIncrement(UnaryOperatorKind kind) {
		return kind == UnaryOperatorKind.PREINC || kind == UnaryOperatorKind.PREDEC
				|| kind == UnaryOperatorKind.POSTINC || kind == UnaryOperatorKind.POSTDEC;
	}
}
