/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.Collection;
import java.util.Collections;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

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
	private static final Bindings EMPTY = new Bindings(Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap());

	static final class PlaceholderValue {
		final CtExpression<?> expression;
		final List<CtElement> statements;
		final List<Object> arguments;

		PlaceholderValue(CtExpression<?> expression, List<Object> arguments) {
			this.expression = expression;
			this.statements = null;
			this.arguments = arguments;
		}

		PlaceholderValue(List<CtElement> statements, List<Object> arguments) {
			this.expression = null;
			this.statements = List.copyOf(statements);
			this.arguments = arguments;
		}
	}

	private final Map<String, Object> values;
	private record TypeBinding(CtTypeReference<?> type, boolean exact) {
	}

	private final Map<String, TypeBinding> types;
	private final Map<String, List<String>> localNames;
	private final Map<CtVariable<?>, CtVariable<?>> locals;
	private final Map<String, PlaceholderValue> placeholders;

	private Bindings(Map<String, Object> values, Map<String, TypeBinding> types, Map<String, List<String>> localNames,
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
		Map<String, Object> copy = new LinkedHashMap<>(values);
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
		for (Object value : values.values()) {
			if (value instanceof CtElement) {
				result.add((CtElement) value);
			} else {
				for (Object item : (List<?>) value) {
					result.add((CtElement) item);
				}
			}
		}
		return result;
	}

	List<CtElement> getPlaceholderExpressions() {
		List<CtElement> result = new ArrayList<>();
		for (PlaceholderValue value : placeholders.values()) {
			if (value.expression != null) {
				result.add(value.expression);
			} else {
				result.addAll(value.statements);
			}
		}
		return result;
	}

	Bindings mapValues(UnaryOperator<CtElement> mapping) {
		Map<String, Object> copy = new LinkedHashMap<>();
		for (Map.Entry<String, Object> entry : values.entrySet()) {
			Object value = entry.getValue();
			if (value instanceof CtElement) {
				copy.put(entry.getKey(), mapping.apply((CtElement) value));
			} else {
				List<CtElement> items = new ArrayList<>();
				for (Object item : (List<?>) value) {
					items.add(mapping.apply((CtElement) item));
				}
				copy.put(entry.getKey(), Collections.unmodifiableList(items));
			}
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
		return withValue(name, value);
	}

	/**
	 * Returns a copy of these bindings where the {@link Repeated} hole {@code name} is bound to {@code values}.
	 *
	 * @param name the name of the hole
	 * @param values the elements bound to the hole, may be empty
	 * @return the new bindings, this instance is not modified
	 */
	public Bindings withAll(String name, List<? extends CtElement> values) {
		return withValue(name, List.copyOf(values));
	}

	private Bindings withValue(String name, Object value) {
		Objects.requireNonNull(name, "name");
		Map<String, Object> copy = new LinkedHashMap<>(values);
		copy.put(name, value);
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
		Map<String, List<String>> copy = new LinkedHashMap<>(localNames);
		copy.putIfAbsent(templateName, List.of(targetName));
		return new Bindings(values, types, Collections.unmodifiableMap(copy), locals, placeholders);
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
		return new Bindings(values, types, localNames, Collections.unmodifiableMap(copy), placeholders)
				.withLocalName(templateVariable.getSimpleName(), targetVariable.getSimpleName());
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
		Object value = values.get(name);
		if (value == null) {
			throw new SpoonException("No value is bound to hole '" + name + "'");
		}
		if (value instanceof List) {
			List<?> list = (List<?>) value;
			if (list.size() == 1) {
				return (CtElement) list.get(0);
			}
			throw new SpoonException("Hole '" + name + "' is repeated, use getAll");
		}
		return (CtElement) value;
	}

	/**
	 * @param name the name of a hole
	 * @return the elements bound to a {@link Repeated} hole, or the single element bound to another hole
	 * @throws SpoonException if the hole is not bound
	 */
	@SuppressWarnings("unchecked")
	public List<CtElement> getAll(String name) {
		Object value = values.get(name);
		if (value == null) {
			throw new SpoonException("No value is bound to hole '" + name + "'");
		}
		return value instanceof List ? (List<CtElement>) value : List.of((CtElement) value);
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
