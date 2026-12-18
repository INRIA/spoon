/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.List;

import spoon.reflect.code.CtAnnotationFieldAccess;
import spoon.reflect.code.CtArrayWrite;
import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtSuperAccess;
import spoon.reflect.code.CtTypeAccess;
import spoon.reflect.code.CtVariableWrite;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.reference.CtTypeReference;
import spoon.support.Experimental;

/**
 * A hole of a {@link Template}. It is declared by a parameter of the template method and matches any
 * expression whose static type is assignable to the type of that parameter. A {@link Repeated} hole
 * matches any number of consecutive list items.
 */
@Experimental
public final class Hole {
	private final String name;
	private final CtTypeReference<?> type;
	private final boolean repeated;
	private final boolean varargs;

	Hole(String name, CtTypeReference<?> type, boolean repeated) {
		this(name, type, repeated, false);
	}

	private Hole(String name, CtTypeReference<?> type, boolean repeated, boolean varargs) {
		this.name = name;
		this.type = type;
		this.repeated = repeated;
		this.varargs = varargs;
	}

	Hole asVarargs() {
		return new Hole(name, type, repeated, true);
	}

	boolean isVarargs() {
		return varargs;
	}

	static CtTypeReference<?> staticType(CtExpression<?> expression) {
		List<CtTypeReference<?>> casts = expression.getTypeCasts();
		if (!casts.isEmpty()) {
			return casts.get(0);
		}
		CtTypeReference<?> type = expression.getType();
		if (isUnresolved(type) && expression.getParent() instanceof CtInvocation && ((CtInvocation<?>) expression.getParent()).getTarget() == expression) {
			CtTypeReference<?> declaring = ((CtInvocation<?>) expression.getParent()).getExecutable().getDeclaringType();
			return declaring == null ? type : declaring;
		}
		return type;
	}

	private static boolean isUnresolved(CtTypeReference<?> type) {
		return type == null || "?".equals(type.getSimpleName());
	}

	public String getName() {
		return name;
	}

	public CtTypeReference<?> getType() {
		return type;
	}

	public boolean isRepeated() {
		return repeated || varargs;
	}

	static boolean isValue(CtElement candidate) {
		return candidate instanceof CtExpression
				&& !(candidate instanceof CtTypeAccess
				|| candidate instanceof CtSuperAccess
				|| candidate instanceof CtAnnotation
				|| candidate instanceof CtAnnotationFieldAccess
				|| candidate instanceof CtVariableWrite
				|| candidate instanceof CtArrayWrite);
	}

	@Override
	public String toString() {
		return (repeated ? "@Repeated " : "") + type + " " + name;
	}
}
