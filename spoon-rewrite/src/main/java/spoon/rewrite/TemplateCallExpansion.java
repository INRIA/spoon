/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.List;

import spoon.SpoonException;
import spoon.reflect.code.BinaryOperatorKind;
import spoon.reflect.code.CtBinaryOperator;
import spoon.reflect.code.CtComment;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLiteral;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.factory.Factory;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.filter.TypeFilter;

final class TemplateCallExpansion {
	private TemplateCallExpansion() {
	}

	static CtElement expand(CtElement root, Bindings bindings) {
		CtElement result = root;
		List<CtInvocation<?>> calls = root.getElements(new TypeFilter<>(CtInvocation.class));
		for (int i = calls.size() - 1; i >= 0; i--) {
			CtInvocation<?> call = calls.get(i);
			CtElement expanded = expandCall(call, bindings);
			if (expanded == null) {
				continue;
			}
			if (call == result) {
				result = expanded;
			} else {
				call.replace(expanded);
			}
		}
		return result;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static CtElement expandCall(CtInvocation<?> call, Bindings bindings) {
		Factory factory = call.getFactory();
		if (TemplateCalls.is(call, "emitCommentBefore")) {
			CtExpression<?> expression = call.getArguments().get(1).clone();
			expression.addComment(factory.Code().createComment(text(call), CtComment.CommentType.BLOCK));
			return expression;
		}
		if (TemplateCalls.is(call, "emitComment")) {
			return factory.Code().createComment(text(call), CtComment.CommentType.BLOCK);
		}
		if (TemplateCalls.is(call, "clazz")) {
			return factory.Code().createClassAccess((CtTypeReference) typeArgument(call));
		}
		if (TemplateCalls.is(call, "isInstance")) {
			CtBinaryOperator<Boolean> instanceOf = factory.Code().createBinaryOperator(call.getArguments().get(0).clone(),
					factory.Code().createTypeAccess(typeArgument(call)), BinaryOperatorKind.INSTANCEOF);
			instanceOf.setType(factory.Type().booleanPrimitiveType());
			return instanceOf;
		}
		if (TemplateCalls.is(call, "anyOf")) {
			throw new SpoonException("anyOf cannot be generated: " + call);
		}
		return null;
	}

	private static String text(CtInvocation<?> call) {
		CtExpression<?> argument = call.getArguments().get(0);
		return argument instanceof CtLiteral ? String.valueOf(((CtLiteral<?>) argument).getValue()) : argument.toString();
	}

	private static CtTypeReference<?> typeArgument(CtInvocation<?> call) {
		if (call.getActualTypeArguments().size() != 1) {
			throw new SpoonException(call + " needs an explicit type argument");
		}
		return call.getActualTypeArguments().get(0).clone();
	}
}
