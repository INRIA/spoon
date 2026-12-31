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
import spoon.reflect.code.CtCatch;
import spoon.reflect.code.CtCatchVariable;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.declaration.ModifierKind;
import spoon.reflect.reference.CtCatchVariableReference;
import spoon.reflect.reference.CtFieldReference;
import spoon.reflect.reference.CtLocalVariableReference;
import spoon.reflect.reference.CtParameterReference;
import spoon.reflect.reference.CtVariableReference;
import spoon.reflect.visitor.CtWalker;
import spoon.reflect.visitor.chain.CtScannerListener;
import spoon.reflect.visitor.chain.ScanningMode;
import spoon.support.Experimental;

import java.util.stream.Stream;

/**
 * Finds references, scopes and declarations of variables.
 * <p>
 * All streams are lazy and sequential.
 */
@Experimental
public final class Variables {

	private Variables() {
	}

	/**
	 * Returns all references to the variable.
	 *
	 * @param variable a field, enum value, local variable, parameter or catch variable
	 * @return the references in scanning order
	 */
	public static Stream<CtVariableReference<?>> references(CtVariable<?> variable) {
		CtElement searchScope = variable instanceof CtField ? variable.getFactory().getModel().getUnnamedModule() : variable;
		return references(variable, searchScope);
	}

	/**
	 * Returns the references to the variable which are located in the given part of the model.
	 *
	 * @param variable a field, enum value, local variable, parameter or catch variable
	 * @param searchScope the element whose subtree is searched.
	 * 	For variables which are not fields it must be the variable itself, to search everything that can refer to it, or a part of its scope.
	 * @return the references in scanning order
	 * @throws SpoonException if a variable which is not a field cannot be referenced from the search scope
	 */
	public static Stream<CtVariableReference<?>> references(CtVariable<?> variable, CtElement searchScope) {
		if (variable instanceof CtField<?> field) {
			DirectReferenceFilter<CtFieldReference<?>> filter = new DirectReferenceFilter<>(field.getReference());
			return searchScope.descendants(CtFieldReference.class)
				.filter(reference -> filter.matches(reference))
				.map(reference -> (CtVariableReference<?>) reference);
		}
		return localReferences(variable, referenceTypeOf(variable), searchScope);
	}

	private static Class<?> referenceTypeOf(CtVariable<?> variable) {
		if (variable instanceof CtLocalVariable) {
			return CtLocalVariableReference.class;
		}
		if (variable instanceof CtParameter) {
			return CtParameterReference.class;
		}
		if (variable instanceof CtCatchVariable) {
			return CtCatchVariableReference.class;
		}
		throw unsupported(variable);
	}

	private static Stream<CtVariableReference<?>> localReferences(CtVariable<?> variable, Class<?> referenceType, CtElement searchScope) {
		LocalTypeCounter localTypes = new LocalTypeCounter();
		Stream<CtElement> elements;
		if (searchScope == variable) {
			elements = scope(variable, localTypes);
		} else {
			CtElement variableParent = variable.getParent();
			boolean isInScope = searchScope.ancestors()
				.peek(localTypes::enter)
				.anyMatch(ancestor -> ancestor == variableParent);
			if (!isInScope) {
				throw new SpoonException("Cannot search for references of variable in wrong scope.");
			}
			elements = CtWalker.of(searchScope).listener(localTypes).stream();
		}
		String name = variable.getSimpleName();
		return elements
			.filter(referenceType::isInstance)
			.<CtVariableReference<?>>map(reference -> (CtVariableReference<?>) reference)
			.filter(reference -> name.equals(reference.getSimpleName()))
			.filter(reference -> !localTypes.isInLocalType() || variable == reference.getDeclaration());
	}

	/**
	 * Returns all elements which might refer to the variable.
	 *
	 * @param variable a field, local variable, parameter or catch variable
	 * @return the elements in scanning order
	 */
	public static Stream<CtElement> scope(CtVariable<?> variable) {
		return scope(variable, null);
	}

	/**
	 * Returns all elements which might refer to the variable and lets the listener control which subtrees are entered.
	 *
	 * @param variable a field, local variable, parameter or catch variable
	 * @param listener the listener or null for none
	 * @return the elements in scanning order
	 */
	public static Stream<CtElement> scope(CtVariable<?> variable, @Nullable CtScannerListener listener) {
		if (variable instanceof CtLocalVariable) {
			return Siblings.selfAndNext(variable)
				.flatMap(sibling -> CtWalker.of(sibling).listener(listener).stream())
				.filter(element -> element != variable);
		}
		if (variable instanceof CtParameter) {
			CtExecutable<?> executable = variable.getParent(CtExecutable.class);
			return executable == null ? Stream.empty() : CtWalker.of(executable).listener(listener).stream();
		}
		if (variable instanceof CtCatchVariable) {
			return CtWalker.of(variable.getParent(CtCatch.class).getBody()).listener(listener).stream();
		}
		if (variable instanceof CtField<?> field) {
			return fieldScopeRoots(field).flatMap(root -> CtWalker.of(root).listener(listener).stream());
		}
		throw unsupported(variable);
	}

	private static Stream<? extends CtElement> fieldScopeRoots(CtField<?> field) {
		if (field.hasModifier(ModifierKind.PRIVATE)) {
			return Stream.of(field.getTopLevelType());
		}
		if (field.hasModifier(ModifierKind.PUBLIC)) {
			return field.getFactory().getModel().getAllModules().stream();
		}
		if (field.hasModifier(ModifierKind.PROTECTED)) {
			SubtypeFilter isSubtype = new SubtypeFilter(field.getDeclaringType().getReference());
			return field.getFactory().getModel().elements(CtType.class).filter(type -> isSubtype.matches(type));
		}
		return Stream.of(field.getTopLevelType().getPackage());
	}

	/**
	 * Returns the variables which might be referenced from the given element.
	 * The variables of the nearest enclosing blocks come first,
	 * followed by the fields of the enclosing types and their supertypes.
	 *
	 * @param element the element where a variable is or might be used
	 * @return the visible variables, nearest first
	 */
	public static Stream<CtVariable<?>> declarationCandidates(CtElement element) {
		return new VariableDeclarationCandidates(element, null).stream();
	}

	/**
	 * Returns the variables with the given name which might be referenced from the given element.
	 * The first one is the variable which is not hidden by another one.
	 *
	 * @param element the element where a variable is or might be used
	 * @param variableName the simple name of the variable
	 * @return the visible variables, nearest first
	 */
	public static Stream<CtVariable<?>> declarationCandidates(CtElement element, String variableName) {
		return new VariableDeclarationCandidates(element, variableName).stream();
	}

	private static SpoonException unsupported(CtVariable<?> variable) {
		return new SpoonException("Unsupported variable of type " + variable.getClass().getName());
	}

	private static final class LocalTypeCounter implements CtScannerListener {
		private int depth;

		@Override
		public ScanningMode enter(CtElement element) {
			if (element instanceof CtType) {
				depth++;
			}
			return ScanningMode.NORMAL;
		}

		@Override
		public void exit(CtElement element) {
			if (element instanceof CtType) {
				depth--;
			}
		}

		boolean isInLocalType() {
			return depth > 0;
		}
	}
}
