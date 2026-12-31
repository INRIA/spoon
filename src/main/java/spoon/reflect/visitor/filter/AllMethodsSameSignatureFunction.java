/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor.filter;



import spoon.reflect.code.CtLambda;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.visitor.chain.CtConsumableFunction;
import spoon.reflect.visitor.chain.CtConsumer;
import spoon.reflect.visitor.chain.CtQuery;
import spoon.reflect.visitor.chain.CtQueryAware;

/**
 * Returns all methods/lambdas with same signature in related inheritance hierarchies.
 * It can be be used to found all other methods, which has to be changed if signature of method or lambda expression has to be changed.<br>
 *
 * Expects {@link CtExecutable} as input
 * and produces all {@link CtExecutable}s,
 * which have same signature and are declared in sub/super classes or sub/super interfaces of this or related inheritance hierarchy.<br>
 *
 * It makes sense to call this mapping functions for {@link CtMethod} and {@link CtLambda} instances
 * and then it returns {@link CtMethod} and {@link CtLambda} instance which overrides each other or have same signature.
 *
 * @deprecated use {@link Methods#withSameSignature(CtExecutable)} instead
 */
@Deprecated(since = "11.6.0", forRemoval = true)
public class AllMethodsSameSignatureFunction implements CtConsumableFunction<CtExecutable<?>>, CtQueryAware {

	private boolean includingSelf = false;
	private boolean includingLambdas = true;
	private CtQuery query;

	public AllMethodsSameSignatureFunction() {
	}

	/**
	 * @param includingSelf if true then input element is sent to output too. By default it is false.
	 */
	public AllMethodsSameSignatureFunction includingSelf(boolean includingSelf) {
		this.includingSelf = includingSelf;
		return this;
	}

	/**
	 * @param includingLambdas if true then extra search for {@link CtLambda} executables,
	 * with same signature will be processed too.
	 * If false, then it returns only {@link CtMethod} instances.
	 * By default it is true.
	 */
	public AllMethodsSameSignatureFunction includingLambdas(boolean includingLambdas) {
		this.includingLambdas = includingLambdas;
		return this;
	}

	@Override
	public void apply(final CtExecutable<?> targetExecutable, final CtConsumer<Object> outputConsumer) {
		new SameSignatureSearch(targetExecutable, includingSelf, includingLambdas).stream()
			.anyMatch(executable -> {
				outputConsumer.accept(executable);
				return query.isTerminated();
			});
	}

	@Override
	public void setQuery(CtQuery query) {
		this.query = query;
	}
}
