/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor.filter;

import org.jspecify.annotations.Nullable;
import spoon.SpoonException;
import spoon.reflect.code.CtLambda;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtType;
import spoon.support.visitor.SubInheritanceHierarchyResolver;
import spoon.support.adaption.TypeAdaptor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

final class SameSignatureSearch {

	private final CtExecutable<?> start;
	private final boolean includingSelf;
	private final boolean includingLambdas;
	private final LambdaFilter lambdaFilter = new LambdaFilter();
	private final List<CtMethod<?>> relatedMethods = new ArrayList<>();
	private final Set<String> visitedTypes = new HashSet<>();
	private final Queue<CtType<?>> typesToCheck = new ArrayDeque<>();
	private SubInheritanceHierarchyResolver subtypes;
	private boolean hasNewSupertypes;

	SameSignatureSearch(CtExecutable<?> start, boolean includingSelf, boolean includingLambdas) {
		this.start = start;
		this.includingSelf = includingSelf;
		this.includingLambdas = includingLambdas;
	}

	Stream<CtExecutable<?>> stream() {
		Stream<Supplier<Stream<CtExecutable<?>>>> phases;
		if (start instanceof CtLambda<?> lambda) {
			phases = Stream.of(
				() -> includingSelf && includingLambdas ? Stream.of(start) : Stream.empty(),
				() -> {
					CtMethod<?> implementedMethod = lambda.getOverriddenMethod();
					relatedMethods.add(implementedMethod);
					return Stream.ofNullable(implementedMethod);
				},
				this::methodsInHierarchies,
				this::lambdas);
		} else if (start instanceof CtMethod<?> method) {
			relatedMethods.add(method);
			phases = Stream.of(
				() -> includingSelf ? Stream.of(start) : Stream.empty(),
				this::methodsInHierarchies,
				this::lambdas);
		} else {
			return includingSelf ? Stream.of(start) : Stream.empty();
		}
		return phases.flatMap(Supplier::get);
	}

	private Stream<CtExecutable<?>> methodsInHierarchies() {
		CtType<?> declaringType = relatedMethods.get(0).getDeclaringType();
		subtypes = new SubInheritanceHierarchyResolver(declaringType.getFactory().getModel().getRootPackage());
		addSupertype(declaringType);
		typesToCheck.add(declaringType);
		return Stream.<CtType<?>>iterate(nextTypeToCheck(), Objects::nonNull, type -> nextTypeToCheck())
			.flatMap(type -> methodsInSupertypesOf(type).stream());
	}

	private @Nullable CtType<?> nextTypeToCheck() {
		if (typesToCheck.isEmpty() && hasNewSupertypes) {
			hasNewSupertypes = false;
			subtypes.subTypesInPackage().forEach(typesToCheck::add);
		}
		return typesToCheck.poll();
	}

	private void addSupertype(CtType<?> type) {
		lambdaFilter.addImplementingInterface(type);
		subtypes.addSuperType(type);
		hasNewSupertypes = true;
	}

	private List<CtMethod<?>> methodsInSupertypesOf(CtType<?> type) {
		TypeAdaptor typeAdaptor = new TypeAdaptor(type);
		CtMethod<?> relatedMethod = relatedMethodInHierarchyOf(typeAdaptor);
		List<CtMethod<?>> found = new ArrayList<>();
		TypeHierarchy.of(typeAdaptor.getHierarchyStart()).distinct(visitedTypes).members(CtMethod.class)
			.filter(method -> method != relatedMethod && typeAdaptor.isSameSignature(relatedMethod, method))
			.forEach(method -> found.add(method));
		for (CtMethod<?> method : found) {
			relatedMethods.add(method);
			addSupertype(method.getDeclaringType());
		}
		return found;
	}

	private CtMethod<?> relatedMethodInHierarchyOf(TypeAdaptor typeAdaptor) {
		for (CtMethod<?> method : relatedMethods) {
			if (typeAdaptor.isSubtypeOf(method.getDeclaringType().getReference())) {
				return method;
			}
		}
		throw new SpoonException("No target executable was found in super type hiearchy of class typing context");
	}

	private Stream<CtExecutable<?>> lambdas() {
		if (!includingLambdas) {
			return Stream.empty();
		}
		return start.getFactory().getModel().elements(CtLambda.class)
			.filter(lambda -> lambda != start && lambdaFilter.matches(lambda))
			.map(lambda -> (CtExecutable<?>) lambda);
	}
}
