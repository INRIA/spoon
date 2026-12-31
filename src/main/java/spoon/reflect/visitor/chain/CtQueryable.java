/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor.chain;

import spoon.reflect.declaration.CtElement;
import spoon.reflect.visitor.Filter;

/**
 * Represents an object on which one can make queries.
 * It is implemented
 * <ol>
 * <li> by {@link CtElement} to allow creation of a new query on
 * children of an element.
 * <li> by {@link CtQuery} to allow reusable queries and chaining query steps.
 * </ol>
 *
 * The main methods are documented in CtQuery
 * <p>
 * You might want to use {@link Filter} with {@link CtElement#getElements(Filter)} instead.
 *
 * @deprecated use the streams returned by {@link spoon.reflect.declaration.CtElement#descendants()} and {@link spoon.reflect.declaration.CtElement#ancestors()} instead
 */
@Deprecated(since = "11.6.0", forRemoval = true)
public interface CtQueryable {

	/**
	 * @see CtQuery#filterChildren(Filter)
	 * @deprecated use streams instead, see {@link CtQueryable}
	 */
	@Deprecated(since = "11.6.0", forRemoval = true)
	<R extends CtElement> CtQuery filterChildren(Filter<R> filter);

	/**
	 * @see CtQuery#map(CtFunction)
	 * @deprecated use streams instead, see {@link CtQueryable}
	 */
	@Deprecated(since = "11.6.0", forRemoval = true)
	<I, R> CtQuery map(CtFunction<I, R> function);

	/**
	 * @see CtQuery#map(CtConsumableFunction)
	 * @deprecated use streams instead, see {@link CtQueryable}
	 */
	@Deprecated(since = "11.6.0", forRemoval = true)
	<I> CtQuery map(CtConsumableFunction<I> queryStep);

}
