/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.test.query_function;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import spoon.Launcher;
import spoon.SpoonException;
import spoon.reflect.CtModel;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLambda;
import spoon.reflect.code.CtLocalVariable;
import spoon.reflect.declaration.CtClass;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtNamedElement;
import spoon.reflect.declaration.CtParameter;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeInformation;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.visitor.CtWalker;
import spoon.reflect.visitor.Filter;
import spoon.reflect.visitor.chain.CtScannerListener;
import spoon.reflect.visitor.chain.ScanningMode;
import spoon.reflect.visitor.filter.CtScannerFunction;
import spoon.reflect.visitor.filter.Methods;
import spoon.reflect.visitor.filter.ParentFunction;
import spoon.reflect.visitor.filter.Siblings;
import spoon.reflect.visitor.filter.SiblingsFunction;
import spoon.reflect.visitor.filter.SuperInheritanceHierarchyFunction;
import spoon.reflect.visitor.filter.TypeHierarchy;
import spoon.reflect.visitor.filter.Variables;
import spoon.support.compiler.VirtualFile;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StreamNavigationTest {

	private static CtModel model;
	private static List<CtElement> elements;

	@BeforeAll
	static void buildModel() {
		Launcher launcher = new Launcher();
		launcher.addInputResource("src/main/java/spoon/reflect/visitor/filter");
		launcher.addInputResource("src/main/java/spoon/support/visitor/equals");
		model = launcher.buildModel();
		elements = model.filterChildren(null).list();
	}

	private static CtModel parse(String code) {
		Launcher launcher = new Launcher();
		launcher.getEnvironment().setComplianceLevel(17);
		launcher.addInputResource(new VirtualFile(code, "Test.java"));
		return launcher.buildModel();
	}

	private static void assertSameElements(Iterator<? extends CtElement> actual, List<? extends CtElement> expected) {
		for (CtElement element : expected) {
			assertThat(actual.hasNext()).isTrue();
			assertThat(actual.next() == element).isTrue();
		}
		assertThat(actual.hasNext()).isFalse();
	}

	private static List<String> names(Stream<? extends CtNamedElement> elements) {
		return elements.map(CtNamedElement::getSimpleName).toList();
	}

	@Test
	void descendantsAreVisitedInScanningOrder() {
		// contract: the push and the pull traversal visit the same elements in the same order as CtQuery
		assertThat(elements).hasSizeGreaterThan(10_000);
		assertSameElements(model.elements().toList().iterator(), elements);
		assertSameElements(model.elements().iterator(), elements);
	}

	@Test
	void walkerNotifiesListenerLikeCtScannerFunction() {
		// contract: enter and exit are called in the same order by both traversals, and skipped elements are not visited
		CtElement root = model.getAllTypes().iterator().next();
		List<String> expectedEvents = new ArrayList<>();
		List<CtElement> expected = root.map(new CtScannerFunction().setListener(new RecordingListener(expectedEvents))).list();

		List<String> pushEvents = new ArrayList<>();
		assertSameElements(CtWalker.of(root).listener(new RecordingListener(pushEvents)).stream().toList().iterator(), expected);
		assertThat(pushEvents).isEqualTo(expectedEvents);

		List<String> pullEvents = new ArrayList<>();
		assertSameElements(CtWalker.of(root).listener(new RecordingListener(pullEvents)).stream().iterator(), expected);
		assertThat(pullEvents).isEqualTo(expectedEvents);
	}

	private static final class RecordingListener implements CtScannerListener {
		private final List<String> events;
		private int count;

		RecordingListener(List<String> events) {
			this.events = events;
		}

		@Override
		public ScanningMode enter(CtElement element) {
			events.add("enter " + element.getClass().getSimpleName());
			count++;
			if (count % 7 == 0) {
				return ScanningMode.SKIP_ALL;
			}
			return count % 5 == 0 ? ScanningMode.SKIP_CHILDREN : ScanningMode.NORMAL;
		}

		@Override
		public void exit(CtElement element) {
			events.add("exit " + element.getClass().getSimpleName());
		}
	}

	@Test
	void walkerCanExcludeTheRoot() {
		CtType<?> root = model.getAllTypes().iterator().next();
		List<CtElement> expected = root.map(new CtScannerFunction().includingSelf(false)).list();
		assertSameElements(CtWalker.of(root).includingRoot(false).stream().toList().iterator(), expected);
		assertSameElements(CtWalker.of(root).includingRoot(false).stream().iterator(), expected);
	}

	@Test
	void walkerStopsAtFirstMatch() {
		// contract: a short-circuited stream does not visit the remaining elements
		List<String> events = new ArrayList<>();
		CtElement root = model.getAllTypes().iterator().next();
		CtWalker.of(root).listener(new RecordingListener(events)).stream().findFirst();
		assertThat(events).containsExactly("enter " + root.getClass().getSimpleName());
	}

	@Test
	void ancestorsAndSiblingsMatchTheDeprecatedFunctions() {
		for (int i = 0; i < elements.size(); i += 13) {
			CtElement element = elements.get(i);
			assertSameElements(element.ancestors().iterator(), element.map(new ParentFunction()).list());
			if (!element.isParentInitialized() || element.getParent() == null) {
				continue;
			}
			assertSameElements(Siblings.of(element).iterator(), element.map(new SiblingsFunction()).list());
			assertSameElements(Siblings.previous(element).iterator(),
				element.map(new SiblingsFunction().mode(SiblingsFunction.Mode.PREVIOUS)).list());
			assertSameElements(Siblings.next(element).iterator(),
				element.map(new SiblingsFunction().mode(SiblingsFunction.Mode.NEXT)).list());
			assertSameElements(Siblings.selfAndNext(element).iterator(),
				element.map(new SiblingsFunction().mode(SiblingsFunction.Mode.NEXT).includingSelf(true)).list());
		}
	}

	@Test
	void supertypesMatchTheDeprecatedFunction() {
		for (CtType<?> type : model.getAllTypes()) {
			for (CtElement start : List.of(type, type.getReference())) {
				for (boolean option : new boolean[]{true, false}) {
					List<String> expectedEvents = new ArrayList<>();
					List<CtType<?>> expected = start.map(new SuperInheritanceHierarchyFunction()
						.includingSelf(option)
						.includingInterfaces(option)
						.interfacesExtendObject(option)
						.setListener(new RecordingListener(expectedEvents))).list();
					List<String> events = new ArrayList<>();
					List<CtType<?>> supertypes = TypeHierarchy.of((CtTypeInformation) start)
						.includingSelf(option)
						.includingInterfaces(option)
						.interfacesExtendObject(option)
						.listener(new RecordingListener(events))
						.supertypes()
						.toList();
					assertSameElements(supertypes.iterator(), expected);
					assertThat(events).isEqualTo(expectedEvents);
				}
			}
		}
	}

	@Test
	void hierarchyFindsMembersAndSubtypes() {
		CtModel hierarchy = parse("""
			interface I { int I_FIELD = 1; }
			class A implements I { private int hidden; int visible; void m() { } }
			class B extends A { private int own; void m() { } }
			class C extends B { }
			""");
		CtType<?> b = type(hierarchy, "B");
		assertThat(names(TypeHierarchy.of(type(hierarchy, "I")).subtypes())).containsExactlyInAnyOrder("A", "B", "C");
		assertThat(names(TypeHierarchy.of(b).includingSelf(true).subtypes())).containsExactly("B", "C");
		assertThat(names(TypeHierarchy.of(b).members(CtField.class))).containsExactly("own", "hidden", "visible", "I_FIELD");
		assertThat(names(TypeHierarchy.of(b).includingInheritedPrivateMembers(false).members(CtField.class)))
			.containsExactly("own", "visible", "I_FIELD");
	}

	private static CtType<?> type(CtModel model, String name) {
		return model.elements(CtType.class)
			.filter(type -> name.equals(type.getSimpleName()))
			.findFirst()
			.orElseThrow();
	}

	@Test
	void variablesAreResolvedThroughLocalClasses() {
		// contract: a variable of a local class which hides the target variable is not mistaken for it
		CtModel code = parse("""
			class A {
				int x;
				void m(int p) {
					int x = p;
					class Local {
						int n() { return x; }
						int o() { int x = 2; return x; }
					}
					System.out.println(x);
				}
			}
			""");
		List<CtLocalVariable> locals = code.elements(CtLocalVariable.class).toList();
		CtVariable<?> outer = locals.get(0);
		CtVariable<?> inner = locals.get(1);
		assertThat(Variables.references(outer)).hasSize(2);
		assertThat(Variables.references(inner)).hasSize(1);
		assertThat(Variables.references(outer, inner.getParent())).isEmpty();
		assertThat(Variables.references(code.elements(CtParameter.class).findFirst().orElseThrow())).hasSize(1);
		assertThat(Variables.references(code.elements(CtField.class).findFirst().orElseThrow())).isEmpty();
		assertThatThrownBy(() -> Variables.references(inner, outer)).isInstanceOf(SpoonException.class);

		CtElement usage = Variables.references(inner).findFirst().orElseThrow();
		assertThat(Variables.declarationCandidates(usage, "x").findFirst().orElseThrow() == inner).isTrue();
		assertThat(names(Variables.declarationCandidates(usage))).containsExactly("x", "x", "p", "x");
	}

	@Test
	void methodsWithSameSignatureIncludeLambdas() {
		CtModel code = parse("""
			interface I { void run(); }
			class A implements I { public void run() { } }
			class B extends A { public void run() { } }
			class C { I i = () -> { }; void run() { } }
			""");
		CtMethod<?> method = type(code, "B").getMethods().iterator().next();
		List<CtExecutable<?>> related = Methods.withSameSignature(method).toList();
		assertThat(related).hasSize(3);
		assertThat(related.get(2)).isInstanceOf(CtLambda.class);
		assertThat(Methods.overridden(method).map(overridden -> overridden.getDeclaringType().getSimpleName()))
			.containsExactlyInAnyOrder("I", "A");
	}

	@Test
	void lambdaFiltersIgnoreElementsOfOtherTypes() {
		// contract: getElements accepts lambdas with a typed parameter and returns a modifiable list
		CtClass<?> type = Launcher.parseClass("""
			class A {
				void m() { m(); hashCode(); }
			}
			""");
		List<CtInvocation<?>> invocations = type.getElements((CtInvocation<?> invocation) -> "m".equals(invocation.getExecutable().getSimpleName()));
		assertThat(invocations).hasSize(1);
		invocations.clear();
		assertThat(type.getElements(null)).hasSize((int) type.descendants().count());
	}

	@Test
	void exceptionsInsideOfLambdaFiltersArePropagated() {
		CtClass<?> type = Launcher.parseClass("class A { }");
		Filter<CtElement> filter = element -> ((String) (Object) element).isEmpty();
		assertThatThrownBy(() -> type.getElements(filter)).isInstanceOf(ClassCastException.class);
	}
}
