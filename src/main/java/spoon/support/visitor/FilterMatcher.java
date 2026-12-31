/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.support.visitor;

import org.jspecify.annotations.Nullable;
import spoon.SpoonException;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.visitor.Filter;
import spoon.support.util.RtHelper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Applies a {@link Filter} to elements of any type. Elements which are not of the type expected by the filter do not match.
 * <p>
 * The expected type of a filter written as a lambda expression is unknown until the lambda was called with an element of another type.
 * The {@link ClassCastException} caused by such a call is not propagated, but exceptions thrown inside the lambda are.
 */
public final class FilterMatcher implements Predicate<CtElement> {

	private final Filter<CtElement> filter;
	private @Nullable Class<?> expectedType;

	private FilterMatcher(Filter<CtElement> filter, @Nullable Class<?> expectedType) {
		this.filter = filter;
		this.expectedType = expectedType;
	}

	/**
	 * Creates a predicate for the given filter.
	 *
	 * @param filter the filter or null to match all elements
	 * @return a predicate which accepts all kinds of elements
	 */
	@SuppressWarnings("unchecked")
	public static Predicate<CtElement> of(@Nullable Filter<?> filter) {
		return filter == null ? element -> true : new FilterMatcher((Filter<CtElement>) filter, declaredTypeOf(filter));
	}

	/**
	 * Collects all elements matched by the filter.
	 *
	 * @param elements the elements to check
	 * @param filter the filter or null to match all elements
	 * @param <T> the type of the elements accepted by the filter
	 * @return a modifiable list of the matching elements
	 */
	@SuppressWarnings("unchecked")
	public static <T extends CtElement> List<T> listMatches(Stream<CtElement> elements, @Nullable Filter<T> filter) {
		return elements.filter(of(filter)).map(element -> (T) element).collect(Collectors.toCollection(ArrayList::new));
	}

	private static @Nullable Class<?> declaredTypeOf(Filter<?> filter) {
		Class<?> filterClass = filter.getClass();
		if (filterClass.getName().contains("$$Lambda")) {
			return null;
		}
		Method method = RtHelper.getMethod(filterClass, "matches", 1);
		if (method == null) {
			throw new SpoonException("The method matches with one parameter was not found on the class " + filterClass.getName());
		}
		return method.getParameterTypes()[0];
	}

	@Override
	public boolean test(CtElement element) {
		if (expectedType != null && !expectedType.isInstance(element)) {
			return false;
		}
		try {
			return filter.matches(element);
		} catch (ClassCastException e) {
			if (expectedType != null || !isCausedByParameterType(e)) {
				throw e;
			}
			expectedType = LambdaParameterTypeDetector.detectTargetClassFromCCE(e, element);
			return false;
		}
	}

	private static boolean isCausedByParameterType(ClassCastException e) {
		StackTraceElement[] stackTrace = e.getStackTrace();
		if (LambdaParameterTypeDetector.INDEX_OF_CALLER_IN_STACK < 0 || stackTrace.length == 0) {
			return true;
		}
		StackTraceElement caller = stackTrace[LambdaParameterTypeDetector.INDEX_OF_CALLER_IN_STACK];
		return "test".equals(caller.getMethodName()) && FilterMatcher.class.getName().equals(caller.getClassName());
	}
}
