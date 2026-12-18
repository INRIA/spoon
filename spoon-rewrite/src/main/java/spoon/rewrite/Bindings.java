/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import spoon.SpoonException;
import spoon.reflect.code.CtExpression;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtVariable;
import spoon.reflect.reference.CtTypeReference;
import spoon.support.Experimental;

/**
 * An immutable assignment of values to a {@link Template}: code elements for its holes, types for its type
 * variables, and target names for the variables it declares.
 */
@Experimental
public final class Bindings {
	private static final Bindings EMPTY = new Bindings(Map.of(), Map.of(), Map.of(), Map.of(), Map.of());

	record PlaceholderValue(CtExpression<?> expression, List<CtElement> statements, List<List<CtElement>> arguments) {
		static PlaceholderValue ofExpression(CtExpression<?> expression, List<List<CtElement>> arguments) {
			return new PlaceholderValue(expression, null, arguments);
		}

		static PlaceholderValue ofStatements(List<CtElement> statements, List<List<CtElement>> arguments) {
			return new PlaceholderValue(null, List.copyOf(statements), arguments);
		}

		boolean isStatements() {
			return statements != null;
		}

		List<CtElement> elements() {
			return isStatements() ? statements : List.of(expression);
		}
	}

	private record TypeBinding(CtTypeReference<?> type, boolean exact) {
	}

	private final Map<String, List<CtElement>> values;
	private final Map<String, TypeBinding> types;
	private final Map<String, List<String>> localNames;
	private final Map<CtVariable<?>, CtVariable<?>> locals;
	private final Map<String, PlaceholderValue> placeholders;

	private Bindings(Map<String, List<CtElement>> values, Map<String, TypeBinding> types, Map<String, List<String>> localNames,
			Map<CtVariable<?>, CtVariable<?>> locals, Map<String, PlaceholderValue> placeholders) {
		this.values = values;
		this.types = types;
		this.localNames = localNames;
		this.locals = locals;
		this.placeholders = placeholders;
	}

	Bindings withPlaceholder(String name, PlaceholderValue value) {
		Map<String, PlaceholderValue> copy = new LinkedHashMap<>(placeholders);
		copy.put(name, value);
		return new Bindings(values, types, localNames, locals, Collections.unmodifiableMap(copy));
	}

	Bindings without(String name) {
		if (!values.containsKey(name)) {
			return this;
		}
		Map<String, List<CtElement>> copy = new LinkedHashMap<>(values);
		copy.remove(name);
		return new Bindings(Collections.unmodifiableMap(copy), types, localNames, locals, placeholders);
	}

	Bindings withExactType(String name, CtTypeReference<?> type) {
		return withType(name, new TypeBinding(type, true));
	}

	boolean isExactType(String name) {
		TypeBinding binding = types.get(name);
		return binding != null && binding.exact();
	}

	PlaceholderValue getPlaceholder(String name) {
		return placeholders.get(name);
	}

	List<CtElement> getValueElements() {
		List<CtElement> result = new ArrayList<>();
		values.values().forEach(result::addAll);
		return result;
	}

	List<CtElement> getPlaceholderElements() {
		List<CtElement> result = new ArrayList<>();
		for (PlaceholderValue value : placeholders.values()) {
			result.addAll(value.elements());
		}
		return result;
	}

	Bindings mapValues(UnaryOperator<CtElement> mapping) {
		Map<String, List<CtElement>> copy = new LinkedHashMap<>();
		for (Map.Entry<String, List<CtElement>> entry : values.entrySet()) {
			copy.put(entry.getKey(), entry.getValue().stream().map(mapping).collect(Collectors.toUnmodifiableList()));
		}
		return new Bindings(Collections.unmodifiableMap(copy), types, localNames, locals, placeholders);
	}

	Collection<CtVariable<?>> getLocalTargets() {
		return locals.values();
	}

	/**
	 * @return bindings without any value
	 */
	public static Bindings empty() {
		return EMPTY;
	}

	/**
	 * Returns a copy of these bindings where the hole {@code name} is bound to {@code value}.
	 *
	 * @param name the name of the hole
	 * @param value the element bound to the hole
	 * @return the new bindings, this instance is not modified
	 */
	public Bindings with(String name, CtElement value) {
		Objects.requireNonNull(value, "value");
		return withAll(name, List.of(value));
	}

	/**
	 * Returns a copy of these bindings where the {@link Repeated} hole {@code name} is bound to {@code values}.
	 *
	 * @param name the name of the hole
	 * @param values the elements bound to the hole, may be empty
	 * @return the new bindings, this instance is not modified
	 */
	public Bindings withAll(String name, List<? extends CtElement> values) {
		Objects.requireNonNull(name, "name");
		Map<String, List<CtElement>> copy = new LinkedHashMap<>(this.values);
		copy.put(name, List.copyOf(values));
		return new Bindings(Collections.unmodifiableMap(copy), types, localNames, locals, placeholders);
	}

	/**
	 * Returns a copy of these bindings where the type variable {@code name} of the template is bound to {@code type}.
	 *
	 * @param name the name of the type variable
	 * @param type the bound type
	 * @return the new bindings, this instance is not modified
	 */
	public Bindings withType(String name, CtTypeReference<?> type) {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(type, "type");
		return withType(name, new TypeBinding(type, isExactType(name)));
	}

	private Bindings withType(String name, TypeBinding binding) {
		Map<String, TypeBinding> copy = new LinkedHashMap<>(types);
		copy.put(name, binding);
		return new Bindings(values, Collections.unmodifiableMap(copy), localNames, locals, placeholders);
	}

	/**
	 * Returns a copy of these bindings where variables declared by the template with the name {@code templateName}
	 * are generated with the name {@code targetName}.
	 *
	 * @param templateName the name of the variable in the template
	 * @param targetName the name to generate
	 * @return the new bindings, this instance is not modified
	 */
	public Bindings withLocalName(String templateName, String targetName) {
		return withLocalNames(templateName, List.of(targetName));
	}

	Bindings withLocalNames(String templateName, List<String> targetNames) {
		Map<String, List<String>> copy = new LinkedHashMap<>(localNames);
		copy.put(templateName, List.copyOf(targetNames));
		return new Bindings(values, types, Collections.unmodifiableMap(copy), locals, placeholders);
	}

	Bindings withoutLocal(CtVariable<?> templateVariable) {
		Map<CtVariable<?>, CtVariable<?>> copy = new IdentityHashMap<>(locals);
		copy.remove(templateVariable);
		Map<String, List<String>> names = new LinkedHashMap<>(localNames);
		names.remove(templateVariable.getSimpleName());
		return new Bindings(values, types, Collections.unmodifiableMap(names), Collections.unmodifiableMap(copy), placeholders);
	}

	List<String> getLocalNames(String templateName) {
		return localNames.getOrDefault(templateName, List.of());
	}

	Bindings withLocal(CtVariable<?> templateVariable, CtVariable<?> targetVariable) {
		Map<CtVariable<?>, CtVariable<?>> copy = new IdentityHashMap<>(locals);
		copy.put(templateVariable, targetVariable);
		Bindings result = new Bindings(values, types, localNames, Collections.unmodifiableMap(copy), placeholders);
		return localNames.containsKey(templateVariable.getSimpleName()) ? result : result.withLocalName(templateVariable.getSimpleName(), targetVariable.getSimpleName());
	}

	CtVariable<?> getLocal(CtVariable<?> templateVariable) {
		return locals.get(templateVariable);
	}

	boolean isLocalTarget(CtVariable<?> targetVariable) {
		return locals.values().stream().anyMatch(v -> v == targetVariable);
	}

	/**
	 * @param name the name of a hole
	 * @return the element bound to the hole, or the only element bound to a {@link Repeated} hole
	 * @throws SpoonException if the hole is not bound or is a {@link Repeated} hole bound to several elements
	 */
	public CtElement get(String name) {
		List<CtElement> bound = getAll(name);
		if (bound.size() != 1) {
			throw new SpoonException("Hole '" + name + "' is repeated, use getAll");
		}
		return bound.get(0);
	}

	/**
	 * @param name the name of a hole
	 * @return the elements bound to a {@link Repeated} hole, or the single element bound to another hole
	 * @throws SpoonException if the hole is not bound
	 */
	public List<CtElement> getAll(String name) {
		List<CtElement> bound = values.get(name);
		if (bound == null) {
			throw new SpoonException("No value is bound to hole '" + name + "'");
		}
		return bound;
	}

	public Optional<CtTypeReference<?>> getType(String typeVariable) {
		return Optional.ofNullable(types.get(typeVariable)).map(TypeBinding::type);
	}

	public Optional<String> getLocalName(String templateName) {
		List<String> names = localNames.get(templateName);
		return names == null ? Optional.empty() : Optional.of(names.get(0));
	}

	/**
	 * @param name the name of a hole
	 * @return true if a value is bound to the hole
	 */
	public boolean contains(String name) {
		return values.containsKey(name);
	}

	@Override
	public String toString() {
		return values + (types.isEmpty() ? "" : " types " + types.values().stream().map(TypeBinding::type).collect(Collectors.toList())) + (localNames.isEmpty() ? "" : " names " + localNames);
	}
}
