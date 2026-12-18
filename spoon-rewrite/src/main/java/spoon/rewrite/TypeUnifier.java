/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.rewrite;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import spoon.SpoonException;
import spoon.reflect.declaration.CtFormalTypeDeclarer;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeMember;
import spoon.reflect.declaration.CtTypeParameter;
import spoon.reflect.reference.CtArrayTypeReference;
import spoon.reflect.reference.CtIntersectionTypeReference;
import spoon.reflect.reference.CtTypeParameterReference;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.reference.CtWildcardReference;

final class TypeUnifier {
	private static final int MAX_SUPERTYPE_DEPTH = 16;

	private final Set<CtTypeParameter> typeVariables;
	private final Map<String, CtTypeParameter> byName = new HashMap<>();

	TypeUnifier(Set<CtTypeParameter> typeVariables) {
		this.typeVariables = typeVariables;
		for (CtTypeParameter parameter : typeVariables) {
			byName.putIfAbsent(parameter.getSimpleName(), parameter);
		}
	}

	boolean isTypeVariable(CtTypeReference<?> type) {
		if (!(type instanceof CtTypeParameterReference) || type instanceof CtWildcardReference) {
			return false;
		}
		CtTypeParameter declaration = ((CtTypeParameterReference) type).getDeclaration();
		if (declaration != null && typeVariables.contains(declaration)) {
			return true;
		}
		return byName.containsKey(type.getSimpleName()) && (declaration == null || isForeign(declaration));
	}

	private boolean isForeign(CtTypeParameter declaration) {
		CtFormalTypeDeclarer declarer = declaration.getTypeParameterDeclarer();
		CtType<?> ownerType = declarer instanceof CtTypeMember ? ((CtTypeMember) declarer).getDeclaringType() : null;
		return typeVariables.stream().map(CtTypeParameter::getTypeParameterDeclarer)
				.noneMatch(owner -> owner == declarer || ownerType != null && owner == ownerType);
	}

	Bindings accept(CtTypeReference<?> required, CtTypeReference<?> actual, Bindings bindings) {
		if (actual == null || "void".equals(actual.getQualifiedName())) {
			return null;
		}
		if (CtTypeReference.NULL_TYPE_NAME.equals(actual.getSimpleName())) {
			return required.isPrimitive() ? null : bindings;
		}
		if (isTypeVariable(required)) {
			CtTypeReference<?> bound = bindings.getType(required.getSimpleName()).orElse(null);
			if (actual.isPrimitive() && bound != null && bound.isPrimitive()) {
				return PrimitiveTypes.widens(actual.getQualifiedName(), bound.getQualifiedName()) ? bindings : null;
			}
			return bindVariable(required.getSimpleName(), actual.isPrimitive() ? actual.box() : actual, bindings, false);
		}
		if (required.isPrimitive()) {
			CtTypeReference<?> primitive = actual.unbox();
			return primitive.isPrimitive() && PrimitiveTypes.widens(primitive.getQualifiedName(), required.getQualifiedName()) ? bindings : null;
		}
		if (required instanceof CtArrayTypeReference) {
			if (!(actual instanceof CtArrayTypeReference)) {
				return null;
			}
			CtTypeReference<?> requiredComponent = ((CtArrayTypeReference<?>) required).getComponentType();
			CtTypeReference<?> actualComponent = ((CtArrayTypeReference<?>) actual).getComponentType();
			if (requiredComponent.isPrimitive() || actualComponent.isPrimitive()) {
				return requiredComponent.getQualifiedName().equals(actualComponent.getQualifiedName()) ? bindings : null;
			}
			return accept(requiredComponent, actualComponent, bindings);
		}
		String requiredName = erasureName(required);
		if (Object.class.getName().equals(requiredName)) {
			return bindings;
		}
		CtTypeReference<?> view = asSupertype(actual.isPrimitive() ? actual.box() : actual, requiredName);
		if (view == null) {
			return null;
		}
		return unifyArguments(required.getActualTypeArguments(), view.getActualTypeArguments(), bindings);
	}

	Bindings unifyArgument(CtTypeReference<?> required, CtTypeReference<?> actual, Bindings bindings) {
		if (required instanceof CtWildcardReference) {
			return unifyWildcard((CtWildcardReference) required, actual, bindings);
		}
		if (isTypeVariable(required)) {
			if (actual instanceof CtWildcardReference) {
				return bindings;
			}
			return bindVariable(required.getSimpleName(), actual, bindings, true);
		}
		if (required instanceof CtArrayTypeReference || actual instanceof CtArrayTypeReference) {
			if (!(required instanceof CtArrayTypeReference) || !(actual instanceof CtArrayTypeReference)) {
				return null;
			}
			return unifyArgument(((CtArrayTypeReference<?>) required).getComponentType(), ((CtArrayTypeReference<?>) actual).getComponentType(), bindings);
		}
		if (!sameErasure(required, actual)) {
			return null;
		}
		return unifyArguments(required.getActualTypeArguments(), actual.getActualTypeArguments(), bindings);
	}

	private Bindings unifyWildcard(CtWildcardReference required, CtTypeReference<?> actual, Bindings bindings) {
		CtTypeReference<?> bound = required.getBoundingType();
		boolean unbounded = bound == null || required.isUpper() && Object.class.getName().equals(erasureName(bound));
		if (unbounded || isTypeVariable(bound) && actual instanceof CtWildcardReference) {
			return bindings;
		}
		if (isTypeVariable(bound)) {
			return required.isUpper() ? bindVariable(bound.getSimpleName(), actual, bindings, false) : bindings;
		}
		CtTypeReference<?> actualBound = actual;
		if (actual instanceof CtWildcardReference) {
			CtWildcardReference wildcard = (CtWildcardReference) actual;
			if (wildcard.isUpper() != required.isUpper() || wildcard.getBoundingType() == null) {
				return null;
			}
			actualBound = wildcard.getBoundingType();
		}
		if (required.isUpper()) {
			return accept(bound, actualBound, bindings);
		}
		return isSubtype(bound, erasureName(actualBound)) ? bindings : null;
	}

	private Bindings unifyArguments(List<CtTypeReference<?>> required, List<CtTypeReference<?>> actual, Bindings bindings) {
		if (required.isEmpty() || required.size() != actual.size()) {
			return bindings;
		}
		Bindings result = bindings;
		for (int i = 0; i < required.size() && result != null; i++) {
			result = unifyArgument(required.get(i), actual.get(i), result);
		}
		return result;
	}

	private Bindings bindVariable(String name, CtTypeReference<?> actual, Bindings bindings, boolean exact) {
		CtTypeReference<?> bound = bindings.getType(name).orElse(null);
		if (bound == null) {
			if (!withinBounds(name, actual)) {
				return null;
			}
			return exact ? bindings.withExactType(name, actual) : bindings.withType(name, actual);
		}
		boolean sameErasure = sameErasure(bound, actual);
		if (exact && actual.isPrimitive() && !bindings.isExactType(name) && sameErasure(bound, actual.box())) {
			return bindings.withExactType(name, actual);
		}
		if (exact) {
			if (sameErasure) {
				return bindings.isExactType(name) ? bindings : bindings.withExactType(name, actual);
			}
			return !bindings.isExactType(name) && isSubtype(bound, erasureName(actual)) && withinBounds(name, actual) ? bindings.withExactType(name, actual) : null;
		}
		if (sameErasure || isSubtype(actual, erasureName(bound))) {
			return bindings;
		}
		if (!bindings.isExactType(name) && isSubtype(bound, erasureName(actual)) && withinBounds(name, actual)) {
			return bindings.withType(name, actual);
		}
		return null;
	}

	private boolean withinBounds(String name, CtTypeReference<?> actual) {
		CtTypeParameter parameter = byName.get(name);
		if (parameter == null || parameter.getSuperclass() == null || CtTypeReference.NULL_TYPE_NAME.equals(actual.getSimpleName())) {
			return true;
		}
		List<CtTypeReference<?>> bounds = new ArrayList<>();
		CtTypeReference<?> superclass = parameter.getSuperclass();
		if (superclass instanceof CtIntersectionTypeReference) {
			bounds.addAll(((CtIntersectionTypeReference<?>) superclass).getBounds());
		} else {
			bounds.add(superclass);
		}
		for (CtTypeReference<?> bound : bounds) {
			if (bound instanceof CtTypeParameterReference) {
				continue;
			}
			String boundName = erasureName(bound);
			if (!Object.class.getName().equals(boundName) && !isSubtype(actual, boundName)) {
				return false;
			}
		}
		return true;
	}

	boolean boundsHold(Bindings bindings) {
		for (CtTypeParameter parameter : typeVariables) {
			CtTypeReference<?> actual = bindings.getType(parameter.getSimpleName()).orElse(null);
			CtTypeReference<?> bound = parameter.getSuperclass();
			if (actual == null || bound == null || !isTypeVariable(bound)) {
				continue;
			}
			CtTypeReference<?> boundValue = bindings.getType(bound.getSimpleName()).orElse(null);
			if (boundValue != null && !CtTypeReference.NULL_TYPE_NAME.equals(actual.getSimpleName())
					&& !isSubtype(actual.isPrimitive() ? actual.box() : actual, erasureName(boundValue))) {
				return false;
			}
		}
		return true;
	}

	static String erasureName(CtTypeReference<?> type) {
		try {
			return type.getTypeErasure().getQualifiedName();
		} catch (SpoonException e) {
			return type.getQualifiedName();
		}
	}

	static boolean sameErasure(CtTypeReference<?> a, CtTypeReference<?> b) {
		if (a == null || b == null) {
			return a == b;
		}
		return erasureName(a).equals(erasureName(b));
	}

	static boolean sameErasures(List<CtTypeReference<?>> a, List<CtTypeReference<?>> b) {
		if (a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			if (!sameErasure(a.get(i), b.get(i))) {
				return false;
			}
		}
		return true;
	}

	static boolean isSubtype(CtTypeReference<?> actual, String requiredName) {
		return asSupertype(actual, requiredName) != null;
	}

	static CtTypeReference<?> asSupertype(CtTypeReference<?> actual, String requiredName) {
		return asSupertype(actual, requiredName, 0);
	}

	private static CtTypeReference<?> asSupertype(CtTypeReference<?> actual, String requiredName, int depth) {
		if (actual == null || depth > MAX_SUPERTYPE_DEPTH) {
			return null;
		}
		if (erasureName(actual).equals(requiredName)) {
			return actual;
		}
		if (actual instanceof CtTypeParameterReference) {
			CtTypeReference<?> bound = actual instanceof CtWildcardReference ? ((CtWildcardReference) actual).getBoundingType() : actual.getTypeErasure();
			return bound == null || bound == actual ? null : asSupertype(bound, requiredName, depth + 1);
		}
		if (actual instanceof CtIntersectionTypeReference) {
			for (CtTypeReference<?> bound : ((CtIntersectionTypeReference<?>) actual).getBounds()) {
				CtTypeReference<?> view = asSupertype(bound, requiredName, depth + 1);
				if (view != null) {
					return view;
				}
			}
			return null;
		}
		CtType<?> declaration;
		try {
			declaration = actual.getTypeDeclaration();
		} catch (SpoonException e) {
			return null;
		}
		if (declaration == null) {
			return null;
		}
		Map<String, CtTypeReference<?>> substitution = substitution(declaration, actual);
		List<CtTypeReference<?>> supertypes = new ArrayList<>(declaration.getSuperInterfaces());
		if (declaration.getSuperclass() != null) {
			supertypes.add(0, declaration.getSuperclass());
		} else if (!Object.class.getName().equals(declaration.getQualifiedName())) {
			supertypes.add(actual.getFactory().Type().objectType());
		}
		for (CtTypeReference<?> supertype : supertypes) {
			CtTypeReference<?> view = asSupertype(substitute(supertype, substitution), requiredName, depth + 1);
			if (view != null) {
				return view;
			}
		}
		return null;
	}

	private static Map<String, CtTypeReference<?>> substitution(CtType<?> declaration, CtTypeReference<?> actual) {
		List<CtTypeParameter> formals = declaration.getFormalCtTypeParameters();
		List<CtTypeReference<?>> arguments = actual.getActualTypeArguments();
		Map<String, CtTypeReference<?>> result = new HashMap<>();
		if (formals.size() == arguments.size()) {
			for (int i = 0; i < formals.size(); i++) {
				result.put(formals.get(i).getSimpleName(), arguments.get(i));
			}
		}
		return result;
	}

	private static CtTypeReference<?> substitute(CtTypeReference<?> type, Map<String, CtTypeReference<?>> substitution) {
		if (type instanceof CtTypeParameterReference && !(type instanceof CtWildcardReference) && substitution.containsKey(type.getSimpleName())) {
			return substitution.get(type.getSimpleName());
		}
		if (type.getActualTypeArguments().isEmpty()) {
			return type;
		}
		CtTypeReference<?> copy = type.clone();
		List<CtTypeReference<?>> arguments = new ArrayList<>();
		for (CtTypeReference<?> argument : type.getActualTypeArguments()) {
			arguments.add(substitute(argument, substitution).clone());
		}
		copy.setActualTypeArguments(arguments);
		return copy;
	}
}
