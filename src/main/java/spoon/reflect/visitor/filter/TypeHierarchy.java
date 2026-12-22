/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor.filter;

import org.jspecify.annotations.Nullable;
import spoon.Launcher;
import spoon.reflect.declaration.CtClass;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeInformation;
import spoon.reflect.declaration.CtTypeMember;
import spoon.reflect.declaration.ModifierKind;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.chain.CtScannerListener;
import spoon.reflect.visitor.chain.ScanningMode;
import spoon.support.Experimental;
import spoon.support.SpoonClassNotFoundException;
import spoon.support.visitor.SubInheritanceHierarchyResolver;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Navigates the inheritance hierarchy of a type.
 * <p>
 * All streams are lazy and sequential.
 * <pre> {@code
 * TypeHierarchy.of(type).includingSelf(true).supertypes().forEach(...);
 * TypeHierarchy.of(type).members(CtMethod.class).filter(...).findFirst();
 * }
 * </pre>
 */
@Experimental
public final class TypeHierarchy {

	private final CtTypeInformation type;
	private boolean includingSelf = false;
	private boolean includingInterfaces = true;
	private boolean interfacesExtendObject = false;
	private boolean failOnClassNotFound = false;
	private boolean includingInheritedPrivateMembers = true;
	private @Nullable CtScannerListener listener;

	private TypeHierarchy(CtTypeInformation type) {
		this.type = type;
	}

	/**
	 * A listener which additionally learns whether the visited type is reached as a class or as an interface.
	 */
	public interface Listener extends CtScannerListener {
		/**
		 * Called before a type of the hierarchy is visited.
		 *
		 * @param type the visited type
		 * @param isClass true if the type is visited as a class, false if it is visited as an interface
		 * @return how the scanning continues
		 */
		ScanningMode enter(CtTypeReference<?> type, boolean isClass);
	}

	/**
	 * Starts navigating at the given type.
	 *
	 * @param type a type or a reference to a type
	 * @return a new hierarchy with default options
	 */
	public static TypeHierarchy of(CtTypeInformation type) {
		return new TypeHierarchy(type);
	}

	/**
	 * Configures whether the start type is part of supertypes and subtypes.
	 *
	 * @param includingSelf true to include the start type. By default, it is excluded.
	 * @return this
	 */
	public TypeHierarchy includingSelf(boolean includingSelf) {
		this.includingSelf = includingSelf;
		return this;
	}

	/**
	 * Configures whether interfaces are part of supertypes and subtypes.
	 *
	 * @param includingInterfaces false to visit classes only. By default, interfaces are included.
	 * @return this
	 */
	public TypeHierarchy includingInterfaces(boolean includingInterfaces) {
		this.includingInterfaces = includingInterfaces;
		return this;
	}

	/**
	 * Configures whether {@link Object} is the last supertype of an interface.
	 *
	 * @param interfacesExtendObject true to visit {@link Object}. By default, it is not visited for interfaces.
	 * @return this
	 */
	public TypeHierarchy interfacesExtendObject(boolean interfacesExtendObject) {
		this.interfacesExtendObject = interfacesExtendObject;
		return this;
	}

	/**
	 * Configures how types which are not on the classpath are handled.
	 *
	 * @param failOnClassNotFound true to throw {@link SpoonClassNotFoundException}. By default, a warning is logged.
	 * @return this
	 */
	public TypeHierarchy failOnClassNotFound(boolean failOnClassNotFound) {
		this.failOnClassNotFound = failOnClassNotFound;
		return this;
	}

	/**
	 * Configures whether private members of supertypes are part of the members.
	 *
	 * @param includingInheritedPrivateMembers false to skip them. By default, they are included.
	 * @return this
	 */
	public TypeHierarchy includingInheritedPrivateMembers(boolean includingInheritedPrivateMembers) {
		this.includingInheritedPrivateMembers = includingInheritedPrivateMembers;
		return this;
	}

	/**
	 * Registers a listener for the type references visited while searching supertypes. The start type is reported too.
	 *
	 * @param listener the listener
	 * @return this
	 */
	public TypeHierarchy listener(CtScannerListener listener) {
		this.listener = listener;
		return this;
	}

	/**
	 * Visits only supertypes whose qualified names are not in the given set yet. Visited names are added to the set.
	 *
	 * @param visitedNames the mutable set of visited qualified names
	 * @return this
	 */
	public TypeHierarchy distinct(Set<String> visitedNames) {
		return listener(new DistinctTypes(visitedNames));
	}

	/**
	 * Returns the declarations of the supertypes. Types whose declaration is not available are skipped.
	 *
	 * @return the supertypes, interfaces of a class before its superclass
	 */
	public Stream<CtType<?>> supertypes() {
		return supertypeReferences().<CtType<?>>map(this::resolve).filter(Objects::nonNull);
	}

	/**
	 * Returns the references to the supertypes as they are used in the extending or implementing type.
	 *
	 * @return the supertypes, interfaces of a class before its superclass
	 */
	public Stream<CtTypeReference<?>> supertypeReferences() {
		return StreamSupport.stream(new SupertypeSpliterator(this), false);
	}

	/**
	 * Returns the subtypes which are part of the model.
	 *
	 * @return the direct and indirect subtypes
	 */
	public Stream<CtType<?>> subtypes() {
		Stream<CtType<?>> subtypes = new SubInheritanceHierarchyResolver(((CtElement) type).getFactory().getModel().getRootPackage())
			.failOnClassNotFound(failOnClassNotFound)
			.includingInterfaces(includingInterfaces)
			.addSuperType(type)
			.subTypesInPackage();
		if (!includingSelf) {
			return subtypes;
		}
		CtType<?> self = type instanceof CtTypeReference<?> reference ? reference.getTypeDeclaration() : (CtType<?>) type;
		return Stream.concat(Stream.ofNullable(self), subtypes);
	}

	/**
	 * Returns the members declared by the type and by all its supertypes.
	 * The members of the type come first. Each supertype is visited once, unless a listener is configured.
	 *
	 * @return the members, including overridden and hidden ones
	 */
	public Stream<CtTypeMember> members() {
		TypeHierarchy declaringTypes = of(type)
			.includingSelf(true)
			.includingInterfaces(includingInterfaces)
			.interfacesExtendObject(interfacesExtendObject)
			.failOnClassNotFound(failOnClassNotFound)
			.listener(listener == null ? new DistinctTypes(new HashSet<>()) : listener);
		String startTypeName = type.getQualifiedName();
		return declaringTypes.supertypes().flatMap(declaringType -> {
			boolean includingPrivate = includingInheritedPrivateMembers || startTypeName.equals(declaringType.getQualifiedName());
			return declaringType.getTypeMembers().stream()
				.filter(member -> includingPrivate || !member.hasModifier(ModifierKind.PRIVATE));
		});
	}

	/**
	 * Returns the members of the given kind, see {@link #members()}.
	 *
	 * @param memberType the class of the members, for example {@code CtMethod.class}
	 * @param <T> the type of the members
	 * @return the members, including overridden and hidden ones
	 */
	public <T extends CtTypeMember> Stream<T> members(Class<T> memberType) {
		return members().filter(memberType::isInstance).map(memberType::cast);
	}

	private @Nullable CtType<?> resolve(CtTypeReference<?> reference) {
		try {
			return reference.getTypeDeclaration();
		} catch (SpoonClassNotFoundException e) {
			handleClassNotFound(reference, e);
			return null;
		}
	}

	private void handleClassNotFound(CtTypeReference<?> reference, SpoonClassNotFoundException e) {
		if (failOnClassNotFound) {
			throw e;
		}
		Launcher.LOGGER.warn("Cannot load class: {} with class loader {}", reference.getQualifiedName(), Thread.currentThread().getContextClassLoader());
	}

	private record DistinctTypes(Set<String> visitedNames) implements CtScannerListener {
		@Override
		public ScanningMode enter(CtElement element) {
			return visitedNames.add(((CtTypeInformation) element).getQualifiedName()) ? ScanningMode.NORMAL : ScanningMode.SKIP_ALL;
		}
	}

	private static final class SupertypeSpliterator extends Spliterators.AbstractSpliterator<CtTypeReference<?>> {
		private final TypeHierarchy options;
		private final Deque<Runnable> pending = new ArrayDeque<>();
		private @Nullable CtTypeReference<?> next;

		SupertypeSpliterator(TypeHierarchy options) {
			super(Long.MAX_VALUE, Spliterator.ORDERED | Spliterator.NONNULL);
			this.options = options;
			pending.push(this::visitStartType);
		}

		@Override
		public boolean tryAdvance(Consumer<? super CtTypeReference<?>> action) {
			while (next == null) {
				if (pending.isEmpty()) {
					return false;
				}
				pending.pop().run();
			}
			CtTypeReference<?> current = next;
			next = null;
			action.accept(current);
			return true;
		}

		@Override
		public @Nullable Spliterator<CtTypeReference<?>> trySplit() {
			return null;
		}

		private void visitStartType() {
			CtTypeReference<?> reference;
			CtType<?> declaration;
			if (options.type instanceof CtType<?> startType) {
				declaration = startType;
				reference = startType.getReference();
			} else {
				reference = (CtTypeReference<?>) options.type;
				declaration = resolveStartType(reference);
			}
			boolean isClass = declaration instanceof CtClass;
			if (!isClass && !options.includingInterfaces) {
				return;
			}
			ScanningMode mode = enter(reference, isClass);
			if (mode == ScanningMode.SKIP_ALL) {
				return;
			}
			pending.push(() -> exit(reference));
			if (mode == ScanningMode.NORMAL) {
				if (isClass) {
					pending.push(() -> visitSupertypesOfClass(reference));
				} else {
					if (options.interfacesExtendObject) {
						pending.push(() -> visit(reference.getFactory().Type().objectType(), false, object -> { }));
					}
					pending.push(() -> visitSuperInterfaces(reference));
				}
			}
			if (options.includingSelf) {
				next = reference;
			}
		}

		private static @Nullable CtType<?> resolveStartType(CtTypeReference<?> reference) {
			try {
				return reference.getTypeDeclaration();
			} catch (SpoonClassNotFoundException e) {
				if (!reference.getFactory().getEnvironment().getNoClasspath()) {
					throw e;
				}
				return null;
			}
		}

		private void visitSupertypesOfClass(CtTypeReference<?> type) {
			if (Object.class.getName().equals(type.getQualifiedName())) {
				return;
			}
			pending.push(() -> visitSuperclass(type));
			if (options.includingInterfaces) {
				visitSuperInterfaces(type);
			}
		}

		private void visitSuperclass(CtTypeReference<?> type) {
			CtTypeReference<?> superclass = type.getSuperclass();
			visit(superclass == null ? type.getFactory().Type().objectType() : superclass, true, this::visitSupertypesOfClass);
		}

		private void visitSuperInterfaces(CtTypeReference<?> type) {
			Set<CtTypeReference<?>> superInterfaces;
			try {
				superInterfaces = type.getSuperInterfaces();
			} catch (SpoonClassNotFoundException e) {
				options.handleClassNotFound(type, e);
				return;
			}
			Deque<Runnable> visits = new ArrayDeque<>();
			for (CtTypeReference<?> superInterface : superInterfaces) {
				visits.push(() -> visit(superInterface, false, this::visitSuperInterfaces));
			}
			visits.forEach(pending::push);
		}

		private void visit(CtTypeReference<?> type, boolean isClass, Consumer<CtTypeReference<?>> visitSupertypes) {
			ScanningMode mode = enter(type, isClass);
			if (mode == ScanningMode.SKIP_ALL) {
				return;
			}
			pending.push(() -> exit(type));
			if (mode == ScanningMode.NORMAL) {
				pending.push(() -> visitSupertypes.accept(type));
			}
			next = type;
		}

		private ScanningMode enter(CtTypeReference<?> type, boolean isClass) {
			if (options.listener == null) {
				return ScanningMode.NORMAL;
			}
			return options.listener instanceof Listener typeListener ? typeListener.enter(type, isClass) : options.listener.enter(type);
		}

		private void exit(CtTypeReference<?> type) {
			if (options.listener != null) {
				options.listener.exit(type);
			}
		}
	}
}
