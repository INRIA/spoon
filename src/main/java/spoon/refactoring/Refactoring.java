/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.refactoring;

import spoon.SpoonException;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtAnnotationMethod;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtType;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.reference.CtFieldReference;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.CtScanner;
import spoon.reflect.visitor.Query;
import spoon.reflect.visitor.filter.TypeFilter;

import java.util.HashMap;
import java.util.List;

/**
 * Contains all methods to refactor code elements in the AST.
 */
public final class Refactoring {
	private Refactoring() { }

	/**
	 * Changes name of a type element.
	 *
	 * @param type
	 * 		Type in the AST.
	 * @param name
	 * 		New name of the element.
	 */
	public static void changeTypeName(final CtType<?> type, String name) {
		final String typeQFN = type.getQualifiedName();
		final List<CtTypeReference<?>> references = Query.getElements(type.getFactory(), new TypeFilter<CtTypeReference<?>>(CtTypeReference.class) {
			@Override
			public boolean matches(CtTypeReference<?> reference) {
				return type == reference.getDeclaration();
			}
		});

		type.setSimpleName(name);
		for (CtTypeReference<?> reference : references) {
			reference.setSimpleName(name);
		}

		// adding the new type
		if (type.isTopLevel()) {
			CtCompilationUnit compilationUnit = type.getFactory().CompilationUnit().getOrCreate(type);

			new CtScanner() {

				@Override
				public <T> void visitCtTypeReference(CtTypeReference<T> reference) {
					if (typeQFN.equals(reference.getQualifiedName())) {
						reference.setSimpleName(name);
					}

					super.visitCtTypeReference(reference);
				}
			}.scan(compilationUnit);
		}

	}

	/**
	 * Changes name of a method, propagates the change to the executable references of the model.
	 * If the method is a CtAnnotationMethod, the references in the annotations are changed too.
	 */
	public static void changeMethodName(final CtMethod<?> method, String newName) {
		renameExecutableReferences(method, newName);

		if (method instanceof CtAnnotationMethod<?> annotationMethod) {
			renameAnnotationReferences(annotationMethod, newName);
		}

		method.setSimpleName(newName);
	}

	private static void renameExecutableReferences(CtMethod<?> method, String newName) {
		final List<CtExecutableReference<?>> references = Query.getElements(method.getFactory(), new TypeFilter<>(CtExecutableReference.class) {
			@Override
			public boolean matches(CtExecutableReference<?> reference) {
				return reference.getDeclaration() == method;
			}
		});

		for (CtExecutableReference<?> reference : references) {
			reference.setSimpleName(newName);
		}
	}

	private static void renameAnnotationReferences(CtAnnotationMethod<?> method, String newName) {
		final List<CtAnnotation<?>> references = Query.getElements(method.getFactory(), new TypeFilter<>(CtAnnotation.class) {
			@Override
			public boolean matches(CtAnnotation<?> annotation) {
				var declaration = annotation.getAnnotationType().getDeclaration();
				return method.getDeclaringType().equals(declaration);
			}
		});

		String oldName = method.getSimpleName();
		for (var reference : references) {
			var copy = new HashMap<>(reference.getValues());
			if (copy.containsKey(oldName)) {
				var oldValue = copy.remove(oldName);
				copy.put(newName, oldValue);
				reference.setValues(copy);
			}
		}
	}

	/** See doc in {@link CtMethod#copyMethod()} */
	public static CtMethod<?> copyMethod(final CtMethod<?> method) {
		CtMethod<?> clone = method.clone();
		StringBuilder tentativeTypeName = new StringBuilder(method.getSimpleName() + "Copy");
		CtType parent = method.getParent(CtType.class);
		if (parent != null) {
			while (!parent.getMethodsByName(tentativeTypeName.toString()).isEmpty()) {
				tentativeTypeName.append("X");
			}
		}
		final String cloneMethodName = tentativeTypeName.toString();
		clone.setSimpleName(cloneMethodName);
		if (parent != null) {
			parent.addMethod(clone);
		}
		new CtScanner() {
			@Override
			public <T> void visitCtExecutableReference(CtExecutableReference<T> reference) {
				CtExecutable<T> declaration = reference.getDeclaration();
				if (declaration == null) {
					// a recursive reference to a method without parent type cannot
					// resolve to its declaration, rename it based on the name
					if (parent == null && reference.getSimpleName().equals(method.getSimpleName())) {
						reference.setSimpleName(cloneMethodName);
					}
					return;
				}
				if (declaration == method) {
					reference.setSimpleName(cloneMethodName);
				}
				// if the method has no parent type, the clone is not added to any type,
				// so the renamed reference cannot resolve to the clone
				if (parent != null && reference.getDeclaration() != clone) {
					throw new SpoonException("post condition broken " + reference);
				}
				super.visitCtExecutableReference(reference);

			}
		}.scan(clone);
		return clone;
	}


	/** See doc in {@link CtType#copyType()} */
	public static CtType<?> copyType(final CtType<?> type) {
		CtType<?> clone = type.clone();
		StringBuilder tentativeTypeName = new StringBuilder(type.getSimpleName() + "Copy");
		while (type.getFactory().Type().get(type.getPackage().getQualifiedName() + "." + tentativeTypeName) != null) {
			tentativeTypeName.append("X");
		}
		final String cloneTypeName = tentativeTypeName.toString();
		clone.setSimpleName(cloneTypeName);
		type.getPackage().addType(clone);
		//fix cloned type name
		new CtScanner() {
			@Override
			public <T> void visitCtTypeReference(CtTypeReference<T> reference) {
				if (reference.getDeclaration() == null) {
					return;
				}
				if (reference.getDeclaration() == type) {
					reference.setSimpleName(cloneTypeName);
				}
				super.visitCtTypeReference(reference);
			}

			@Override
			public <T> void visitCtExecutableReference(CtExecutableReference<T> reference) {
				CtExecutable<T> declaration = reference.getDeclaration();
				if (declaration == null) {
					return;
				}
				if (declaration.hasParent(type)) {
					reference.getDeclaringType().setSimpleName(cloneTypeName);
				}
				super.visitCtExecutableReference(reference);

			}

			@Override
			public <T> void visitCtFieldReference(CtFieldReference<T> reference) {
				CtField<T> declaration = reference.getDeclaration();
				if (declaration == null) {
					return;
				}
				if (declaration.hasParent(type)) {
					reference.getDeclaringType().setSimpleName(cloneTypeName);
				}
				super.visitCtFieldReference(reference);
			}

		}.scan(clone);
		//check that everything is OK
		new CtScanner() {
			@Override
			public <T> void visitCtTypeReference(CtTypeReference<T> reference) {
				if (reference.getDeclaration() == null) {
					return;
				}
				if (reference.getDeclaration().getTopLevelType() != clone) {
					throw new SpoonException("post condition broken " + reference);
				}
				super.visitCtTypeReference(reference);
			}

			@Override
			public <T> void visitCtExecutableReference(CtExecutableReference<T> reference) {
				CtExecutable<T> declaration = reference.getDeclaration();
				if (declaration == null) {
					return;
				}
				if (!declaration.hasParent(clone)) {
					throw new SpoonException("post condition broken " + reference);
				}
				super.visitCtExecutableReference(reference);

			}

			@Override
			public <T> void visitCtFieldReference(CtFieldReference<T> reference) {
				CtField<T> declaration = reference.getDeclaration();
				if (declaration == null) {
					return;
				}
				if (!declaration.hasParent(clone)) {
					throw new SpoonException("post condition broken " + reference);
				}
				super.visitCtFieldReference(reference);
			}

		}.scan(clone);
		return clone;
	}

	/**
	 * Changes name of a {@link CtLocalVariable}.
	 *
	 * @param localVariable
	 * 		to be renamed {@link CtLocalVariable} in the AST.
	 * @param newName
	 * 		New name of the element.
	 * @throws RefactoringException when rename to newName would cause model inconsistency, like ambiguity, shadowing of other variables, etc.
	 */
	public static void changeLocalVariableName(CtLocalVariable<?> localVariable, String newName) throws RefactoringException {
		new CtRenameLocalVariableRefactoring().setTarget(localVariable).setNewName(newName).refactor();
	}

	/**
	 * Removes all deprecated methods for all java files in the given path.
	 *
	 * <b>Only use it if you have &gt; jdk8. Older jdk versions may result in wrong results.</b>
	 * Only removes deprecated methods, that are no longer invoked by any method or
	 * field. If a deprecated method is invoked by a deprecated method only, which
	 * can be removed, the deprecated method is removed too.
	 *
	 * Result is written to /$Path/$Package. For different output folder see
	 * {@link Refactoring#removeDeprecatedMethods(String, String)}.
	 *
	 * @param path Path to java files in folder.
	 */
	public static void removeDeprecatedMethods(String path) {
		new CtDeprecatedRefactoring().removeDeprecatedMethods(path);
	}

	/**
	 * Removes all deprecated methods for all java files in the given path.
	 *
	 * <b>Only use it if you have &gt; jdk8. Older jdk versions may result in wrong results.</b>
	 * Only removes deprecated methods, that are no longer invoked by any method or
	 * field. If a deprecated method is invoked by a deprecated method only, which
	 * can be removed, the deprecated method is removed too.
	 *
	 * @param input      Path to java files in folder.
	 * @param resultPath Path for the refactored java files.
	 */
	public static void removeDeprecatedMethods(String input, String resultPath) {
		new CtDeprecatedRefactoring().removeDeprecatedMethods(input, resultPath);
	}
}
