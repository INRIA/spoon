/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor.filter;

import spoon.SpoonException;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.reference.CtLocalVariableReference;
import spoon.reflect.visitor.chain.CtConsumableFunction;
import spoon.reflect.visitor.chain.CtConsumer;

/**
 * This mapping function expects a {@link CtLocalVariable} as input
 * and returns all {@link CtLocalVariableReference}s, which refers this input.
 * <br>
 * Usage:<br>
 * <pre> {@code
 * CtLocalVariable var = ...;
 * var
 *   .map(new LocalVariableReferenceFunction())
 *   .forEach((CtLocalVariableReference ref)->...process references...);
 * }
 * </pre>
 *
 * @deprecated use {@link Variables#references(spoon.reflect.declaration.CtVariable)} instead
 */
@Deprecated(since = "11.6.0", forRemoval = true)
public class LocalVariableReferenceFunction implements CtConsumableFunction<CtElement> {
	final CtVariable<?> targetVariable;
	final Class<?> variableClass;

	public LocalVariableReferenceFunction() {
		this(CtLocalVariable.class);
	}

	/**
	 * This constructor allows to define input local variable - the one for which this function will search for.
	 * In such case the input of mapping function represents the scope
	 * where this local variable is searched for.
	 * @param localVariable - the local variable declaration which is searched in scope of input element of this mapping function.
	 */
	public LocalVariableReferenceFunction(CtLocalVariable<?> localVariable) {
		this(CtLocalVariable.class, localVariable);
	}

	LocalVariableReferenceFunction(Class<?> variableClass) {
		this.variableClass = variableClass;
		this.targetVariable = null;
	}

	LocalVariableReferenceFunction(Class<?> variableClass, CtVariable<?> variable) {
		this.variableClass = variableClass;
		this.targetVariable = variable;
	}

	@Override
	public void apply(final CtElement scope, CtConsumer<Object> outputConsumer) {
		CtVariable<?> var = targetVariable;
		if (var == null) {
			if (variableClass.isInstance(scope)) {
				var = (CtVariable<?>) scope;
			} else {
				throw new SpoonException("The input of " + getClass().getSimpleName() + " must be a " + variableClass.getSimpleName() + " but is " + scope.getClass().getSimpleName());
			}
		}
		Variables.references(var, scope).forEach(outputConsumer::accept);
	}
}
