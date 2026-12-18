/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.List;

import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.code.CtUnaryOperator;
import spoon.reflect.code.UnaryOperatorKind;
import spoon.reflect.declaration.CtElement;

final class Negation {
	private Negation() {
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	static CtExpression<?> negate(CtExpression<?> expression) {
		if (ElementMatcher.isAnyOf(expression)) {
			CtInvocation<?> anyOf = (CtInvocation<?>) expression;
			List<CtExpression<?>> negated = new ArrayList<>();
			for (CtExpression<?> alternative : new ArrayList<>(anyOf.getArguments())) {
				alternative.setParent(null);
				negated.add(negate(alternative));
			}
			anyOf.setArguments(negated);
			return anyOf;
		}
		if (isNot(expression)) {
			CtExpression<?> operand = ((CtUnaryOperator<?>) expression).getOperand();
			operand.setParent(null);
			return operand;
		}
		if (expression instanceof CtLiteral && ((CtLiteral<?>) expression).getValue() instanceof Boolean) {
			CtLiteral literal = (CtLiteral) expression;
			literal.setValue(!((Boolean) literal.getValue()));
			return literal;
		}
		if (expression instanceof CtBinaryOperator && expression.getTypeCasts().isEmpty()) {
			CtBinaryOperator<?> binary = (CtBinaryOperator<?>) expression;
			if (binary.getKind() == BinaryOperatorKind.AND || binary.getKind() == BinaryOperatorKind.OR) {
				CtExpression<?> left = binary.getLeftHandOperand();
				CtExpression<?> right = binary.getRightHandOperand();
				left.setParent(null);
				right.setParent(null);
				binary.setLeftHandOperand((CtExpression) negate(left));
				binary.setRightHandOperand((CtExpression) negate(right));
				binary.setKind(binary.getKind() == BinaryOperatorKind.AND ? BinaryOperatorKind.OR : BinaryOperatorKind.AND);
				return binary;
			}
			BinaryOperatorKind flipped = flippedKind(binary);
			if (flipped != null) {
				binary.setKind(flipped);
				return binary;
			}
		}
		CtUnaryOperator not = expression.getFactory().Core().createUnaryOperator();
		not.setKind(UnaryOperatorKind.NOT);
		not.setType(expression.getFactory().Type().booleanPrimitiveType());
		not.setOperand(expression);
		return not;
	}

	static boolean isNot(CtElement element) {
		return element instanceof CtUnaryOperator && ((CtUnaryOperator<?>) element).getKind() == UnaryOperatorKind.NOT
				&& ((CtUnaryOperator<?>) element).getTypeCasts().isEmpty();
	}

	private static BinaryOperatorKind flippedKind(CtBinaryOperator<?> binary) {
		BinaryOperatorKind negated = negate(binary.getKind());
		if (negated == null || isOrdering(binary.getKind()) && !(isIntegral(binary.getLeftHandOperand()) && isIntegral(binary.getRightHandOperand()))) {
			return null;
		}
		return negated;
	}

	private static BinaryOperatorKind negate(BinaryOperatorKind kind) {
		switch (kind) {
		case EQ:
			return BinaryOperatorKind.NE;
		case NE:
			return BinaryOperatorKind.EQ;
		case LT:
			return BinaryOperatorKind.GE;
		case GE:
			return BinaryOperatorKind.LT;
		case GT:
			return BinaryOperatorKind.LE;
		case LE:
			return BinaryOperatorKind.GT;
		default:
			return null;
		}
	}

	private static boolean isOrdering(BinaryOperatorKind kind) {
		return kind == BinaryOperatorKind.LT || kind == BinaryOperatorKind.LE || kind == BinaryOperatorKind.GT || kind == BinaryOperatorKind.GE;
	}

	private static boolean isIntegral(CtExpression<?> operand) {
		return PrimitiveTypes.isIntegral(Expressions.staticType(operand));
	}

	static boolean isSimplyNegatable(CtExpression<?> expression) {
		if (!expression.getTypeCasts().isEmpty()) {
			return false;
		}
		if (expression instanceof CtBinaryOperator) {
			return flippedKind((CtBinaryOperator<?>) expression) != null;
		}
		return isNot(expression)
				|| expression instanceof CtLiteral && ((CtLiteral<?>) expression).getValue() instanceof Boolean;
	}
}
