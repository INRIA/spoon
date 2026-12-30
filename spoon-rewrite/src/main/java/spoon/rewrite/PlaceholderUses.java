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

import spoon.reflect.code.CtExpression;
import spoon.reflect.code.CtVariableAccess;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.visitor.filter.TypeFilter;

final class PlaceholderUses {
	private PlaceholderUses() {
	}

	static List<CtElement> find(CtElement root, Object argument) {
		return find(root, argument, false);
	}

	static List<CtElement> find(CtElement root, Object argument, boolean ignoreCasts) {
		List<CtElement> result = new ArrayList<>();
		if (argument instanceof CtVariable) {
			for (CtVariableAccess<?> access : root.getElements(new TypeFilter<>(CtVariableAccess.class))) {
				if (access.getVariable() != null && access.getVariable().getDeclaration() == argument) {
					result.add(access);
				}
			}
		} else {
			collectEqual(root, (CtElement) argument, ignoreCasts, result);
		}
		return result;
	}

	private static void collectEqual(CtElement element, CtElement value, boolean ignoreCasts, List<CtElement> result) {
		if (element instanceof CtExpression && (element.equals(value) || ignoreCasts && equalsWithoutCasts((CtExpression<?>) element, value))) {
			result.add(element);
			return;
		}
		for (CtElement child : element.getDirectChildren()) {
			collectEqual(child, value, ignoreCasts, result);
		}
	}

	private static boolean equalsWithoutCasts(CtExpression<?> element, CtElement value) {
		if (element.getTypeCasts().isEmpty()) {
			return false;
		}
		CtExpression<?> copy = element.clone();
		copy.setTypeCasts(new ArrayList<>());
		return copy.equals(value);
	}

}
