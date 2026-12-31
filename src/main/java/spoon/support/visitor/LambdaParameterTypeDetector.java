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
import spoon.reflect.declaration.CtType;

import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects the parameter type of lambda expressions, which is not available at runtime,
 * from the {@link ClassCastException} thrown when they are called with an argument of another type.
 */
public final class LambdaParameterTypeDetector {

	private LambdaParameterTypeDetector() {
	}

	private static final String JDK9_BASE_PREFIX = "java.base/";

	//Pre jdk11 ClassCastException message parsing
	private static final Pattern cceMessagePattern = Pattern.compile("(\\S+) cannot be cast to (\\S+)");

	//In some implementation of jdk11 the message for ClassCastException is slightly different
	private static final Pattern cceMessagePattern2 = Pattern.compile("class (\\S+) cannot be cast to class (\\S+)(.*)");

	/**
	 * The index of the caller of a lambda in the stack trace of a {@link ClassCastException} caused by the type of the lambda parameter,
	 * or a negative number if the parameter type cannot be detected on this JVM.
	 */
	public static final int INDEX_OF_CALLER_IN_STACK = getIndexOfCallerInStackOfLambda();
	/**
	 * JVM implementations reports exception in call of lambda in different way.
	 * A) the to be called lambda expression whose input parameters are invalid is on top of stack trace
	 * B) the to be called lambda expression whose input parameters are invalid is NOT in stack trace at all
	 *
	 * This method detects actual behavior of JVM, so the code, which decides whether ClassCastException is expected (part of filtering process)
	 * or unexpected - thrown by clients wrong code works on all JVM implementations
	 */
	private static int getIndexOfCallerInStackOfLambda() {
		Consumer<CtType<?>> f = (CtType<?> t) -> { };
		Consumer<Object> unchecked = (Consumer) f;
		Object obj = new Object();
		try {
			unchecked.accept(obj);
			throw new SpoonException("The lambda expression with input type CtType must throw ClassCastException when input type is Integer. Basic filter contract is violated by JVM!");
		} catch (ClassCastException e) {
			StackTraceElement[] stack = e.getStackTrace();
			for (int i = 0; i < stack.length; i++) {
				if ("getIndexOfCallerInStackOfLambda".equals(stack[i].getMethodName())) {
					//check whether we can detect type of lambda input parameter from CCE
					Class<?> detectedClass = detectTargetClassFromCCE(e, obj);
					if (detectedClass == null || !CtType.class.equals(detectedClass)) {
						//we cannot detect type of lambda input parameter from ClassCastException on this JVM implementation
						//mark it by negative index, so the query engine will fall back to eating of all CCEs and slow implementation
						return -1;
					}
					return i;
				}
			}
			throw new SpoonException("Spoon cannot detect index of caller of lambda expression in stack trace.", e);
		}
	}

	private static @Nullable Class<?> processCCE(String objectClassName, String expectedClassName, Object input) {
		if (objectClassName.startsWith(JDK9_BASE_PREFIX)) {
			objectClassName = objectClassName.substring(JDK9_BASE_PREFIX.length());
		}
		if (objectClassName.equals(input.getClass().getName())) {
			try {
				return Class.forName(expectedClassName);
			} catch (ClassNotFoundException e1) {
				/*
				 * It wasn't able to load the expected class from the CCE.
				 * OK, so we cannot optimize next call and we have to let JVM to throw next CCE, but it is only performance problem. Not functional.
				 */
			}
		}
		return null;
	}

	/**
	 * Detects the class to which the input could not be cast.
	 *
	 * @param e the exception thrown by the call of the lambda
	 * @param input the argument of the call
	 * @return the expected class or null if it is unknown
	 */
	public static @Nullable Class<?> detectTargetClassFromCCE(ClassCastException e, Object input) {
		//detect expected class from CCE message, because we have to quickly and silently ignore elements of other types
		String message = e.getMessage();
		if (message != null) {
			Matcher m = cceMessagePattern.matcher(message);
			if (m.matches()) {
				return processCCE(m.group(1), m.group(2), input);
			} else {
				Matcher m2 = cceMessagePattern2.matcher(message);
				if (m2.matches()) {
					return processCCE(m2.group(1), m2.group(2), input);
				}
			}
		}
		return null;
	}
}
