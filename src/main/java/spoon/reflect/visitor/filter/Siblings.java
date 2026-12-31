/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor.filter;

import spoon.reflect.declaration.CtElement;
import spoon.reflect.path.CtRole;
import spoon.reflect.visitor.CtScanner;
import spoon.support.Experimental;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Finds the elements which have the same parent as a given element, in the order in which {@link CtScanner} visits them.
 */
@Experimental
public final class Siblings {

	private Siblings() {
	}

	/**
	 * Returns all siblings of the element, without the element itself.
	 *
	 * @param element the element whose siblings are searched
	 * @return the siblings in scanning order
	 */
	public static Stream<CtElement> of(CtElement element) {
		return Stream.concat(previous(element), next(element));
	}

	/**
	 * Returns the siblings which are scanned before the element.
	 *
	 * @param element the element whose siblings are searched
	 * @return the siblings in scanning order
	 */
	public static Stream<CtElement> previous(CtElement element) {
		List<CtElement> children = childrenOfParent(element);
		int index = indexOf(children, element);
		return children.subList(0, index < 0 ? children.size() : index).stream();
	}

	/**
	 * Returns the siblings which are scanned after the element.
	 *
	 * @param element the element whose siblings are searched
	 * @return the siblings in scanning order
	 */
	public static Stream<CtElement> next(CtElement element) {
		return selfAndNext(element).skip(1);
	}

	/**
	 * Returns the element followed by the siblings which are scanned after it.
	 *
	 * @param element the element whose siblings are searched
	 * @return the element and its siblings in scanning order
	 */
	public static Stream<CtElement> selfAndNext(CtElement element) {
		List<CtElement> children = childrenOfParent(element);
		int index = indexOf(children, element);
		return children.subList(index < 0 ? children.size() : index, children.size()).stream();
	}

	private static int indexOf(List<CtElement> children, CtElement element) {
		for (int i = 0; i < children.size(); i++) {
			if (children.get(i) == element) {
				return i;
			}
		}
		return -1;
	}

	private static List<CtElement> childrenOfParent(CtElement element) {
		CtElement parent = element.getParent();
		List<CtElement> children = new ArrayList<>();
		parent.accept(new CtScanner() {
			@Override
			public void scan(CtRole role, CtElement child) {
				if (child != null && child.isParentInitialized() && child.getParent() == parent) {
					children.add(child);
				}
			}

			@Override
			public void scan(CtElement child) {
				scan(null, child);
			}
		});
		return children;
	}
}
