/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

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

	Hole(String name, CtTypeReference<?> type, boolean repeated, boolean varargs) {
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

	public String getName() {
		return name;
	}

	public CtTypeReference<?> getType() {
		return type;
	}

	public boolean isRepeated() {
		return repeated || varargs;
	}

	@Override
	public String toString() {
		return (isRepeated() ? "@Repeated " : "") + type + " " + name;
	}
}
