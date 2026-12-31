/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor.filter;

import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.ModifierKind;
import spoon.reflect.visitor.chain.CtConsumableFunction;
import spoon.reflect.visitor.chain.CtConsumer;

/**
 * This Query expects a {@link CtField} as input
 * and returns all CtElements,
 * which are in visibility scope of that field.
 * In other words, it returns all elements,
 * which might be reference to that field.
 * <br>
 * It can be used to search for variable declarations or
 * variable references which might be in name conflict with input field.
 * <br>
 * Usage:<br>
 * <pre> {@code
 * CtField param = ...;
 * param.map(new FieldScopeFunction()).forEach(...process result...);
 * }
 * </pre>
 *
 * @deprecated use {@link Variables#scope(spoon.reflect.declaration.CtVariable)} instead
 */
@Deprecated(since = "11.6.0", forRemoval = true)
public class FieldScopeFunction implements CtConsumableFunction<CtField<?>> {

	public FieldScopeFunction() {
	}

	@Override
	public void apply(CtField<?> field, CtConsumer<Object> outputConsumer) {
		if (field.hasModifier(ModifierKind.PRIVATE)) {
			searchForPrivateField(field, outputConsumer);
		} else if (field.hasModifier(ModifierKind.PUBLIC)) {
			searchForPublicField(field, outputConsumer);
		} else if (field.hasModifier(ModifierKind.PROTECTED)) {
			searchForProtectedField(field, outputConsumer);
		} else {
			searchForPackageProtectedField(field, outputConsumer);
		}
	}
	protected void searchForPrivateField(CtField<?> field, CtConsumer<Object> outputConsumer) {
		//private field can be referred from the scope of current top level type only and children
		field.getTopLevelType().descendants().forEach(outputConsumer::accept);
	}
	protected void searchForProtectedField(CtField<?> field, CtConsumer<Object> outputConsumer) {
		//protected field can be referred from the scope of current top level type only and children
		SubtypeFilter isSubtype = new SubtypeFilter(field.getDeclaringType().getReference());
		field.getFactory().getModel()
			//search for all types which inherits from declaring type of this field
			.elements(CtType.class)
			.filter(type -> isSubtype.matches(type))
			//visit all elements in scope of these inherited types
			.flatMap(type -> ((CtType<?>) type).descendants())
			.forEach(outputConsumer::accept);
	}
	protected void searchForPublicField(CtField<?> field, CtConsumer<Object> outputConsumer) {
		//public field is visible everywhere
		field.getFactory().getModel().elements().forEach(outputConsumer::accept);
	}
	protected void searchForPackageProtectedField(CtField<?> field, CtConsumer<Object> outputConsumer) {
		//package protected fields are visible in scope of the package of the top level type of the `field`
		field.getTopLevelType().getPackage().descendants().forEach(outputConsumer::accept);
	}
}
