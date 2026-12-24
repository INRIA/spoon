---
title: Navigation and Query
tags: [quering]
keywords: quering, query, filter, ast, elements
---


### Getters


All elements provide a set of appropriate getters to get the children of an element.


```java
methods = ctClass.getMethods();
```

In addition, there exists a generic getter based on the role played by an element with respect to its parent. See `CtRole` ([javadoc](https://spoon.gforge.inria.fr/mvnsites/spoon-core/apidocs/spoon/reflect/path/CtRole.html)) for a complete list of roles.

```java
methods = ctClass.getValueByRole(CtRole.METHOD);
```

While not recommended, it is also possible to get all direct children of an element

```java
allDescendants = ctElement.getDirectChildren();
```


### Filters

A Filter defines a predicate of the form of a `matches` method that
returns `true` if an element has to be selected in the filtering operation.
A Filter is given as parameter to `CtElement#getElements(Filter)` which implements a depth-first search algorithm. During AST traversal, the elements satisfying the matching predicate are selected by the filter.

Here are code examples about the usage of filters. The first example returns all AST nodes of type `CtAssignment`.

```java
// collecting all assignments of a method body
list1 = methodBody.getElements(new TypeFilter(CtAssignment.class));
```

The second example selects all deprecated classes.

```java
// collecting all deprecated classes
list2 = rootPackage.getElements(new AnnotationFilter(Deprecated.class));
```

Now let's consider a user-defined filter that only matches public fields across all classes.

```java
// creating a custom filter to select all public fields
list3 = rootPackage.getElements(
  new AbstractFilter<CtField>(CtField.class) {
    @Override
    public boolean matches(CtField field) {
      return field.getModifiers().contains(ModifierKind.PUBLIC);
    }
  }
);
```

### Scanners


`CtScanner` provides a simple way to visit a node and its children.

```java
//Scanner counting the number of CtFieldWrite
class CounterScanner extends CtScanner {
	private int visited = 0;
	@Override
	public <T> void visitCtFieldWrite(CtFieldWrite<T> fieldWrite) {
		visited++;
	}
}

CounterScanner scanner = new CounterScanner();

//Run the scanner on an element, here the CtClass representing FieldAccessRes
launcher.getFactory().Class().get("FieldAccessRes").accept(scanner);

//scanner.visited now contains the number of children of type CtFieldWrite 
assertEquals(1, scanner.visited);
```

`EarlyTerminatingScanner` is a specialized Class implementing `CtScanner` that stops once `terminate()` has been called.

See also `CtVisitor` ([javadoc](https://spoon.gforge.inria.fr/mvnsites/spoon-core/apidocs/spoon/reflect/visitor/CtVisitor.html)).

### Iterator

`CtIterator` provides an iterator on all transitive children of a node in depth first order.

```java
CtIterator iterator = new CtIterator(root);
while (iterator.hasNext()) {
	CtElement el = iterator.next();
	//do something on each child of root
}
```

`CtBFSIterator` is similar to `CtIterator` but in Breadth first order.

### Streams

Every element and the model provide lazy, typed `java.util.stream.Stream`s, which can be combined with all standard stream operations.

```java
// all public fields
rootPackage.descendants(CtField.class).filter(CtField::isPublic).toList();

// the first deprecated class; the traversal stops as soon as it is found
model.elements(CtClass.class).filter(clazz -> clazz.hasAnnotation(Deprecated.class)).findFirst();

// the closest enclosing loop
element.ancestors().filter(CtLoop.class::isInstance).findFirst();
```

`descendants()` includes the element itself and has the same order as `CtScanner`.
Collect the elements with `toList()` before you modify the visited part of the model.

More specific navigation is available in these classes:

| Class | Purpose |
|-------|---------|
| `TypeHierarchy` | supertypes, subtypes and all members of a type |
| `Variables` | references to a variable, its scope, and the declarations visible at an element |
| `Methods` | overridden methods, and methods and lambdas with the same signature |
| `Siblings` | elements with the same parent |
| `CtWalker` | traversal of a subtree with a `CtScannerListener` that can skip elements |

```java
TypeHierarchy.of(type).members(CtMethod.class).filter(CtMethod::isStatic).toList();
Variables.references(variable).forEach(reference -> System.out.println(reference.getPosition()));
```

### Queries (deprecated)

`CtQuery`, `CtQueryable` (`filterChildren`, `map`), `Factory#createQuery` and the `*Function` classes are deprecated and will be removed. Use streams instead:

| Query | Stream |
|-------|--------|
| `e.filterChildren(new TypeFilter<>(CtInvocation.class)).list()` | `e.descendants(CtInvocation.class).toList()` |
| `e.filterChildren((CtInvocation<?> i) -> test(i)).list()` | `e.descendants(CtInvocation.class).filter(i -> test(i)).toList()` |
| `e.filterChildren(filter).first()` | `e.descendants(X.class).filter(filter::matches).findFirst().orElse(null)` |
| `e.map((CtClass<?> c) -> c.getMethods())` | `stream.flatMap(c -> c.getMethods().stream())` |
| `e.map(new ParentFunction())` | `e.ancestors()` |
| `e.map(new SuperInheritanceHierarchyFunction())` | `TypeHierarchy.of(e).supertypes()` |
| `e.map(new AllTypeMembersFunction(CtField.class))` | `TypeHierarchy.of(e).members(CtField.class)` |
| `e.map(new VariableReferenceFunction())` | `Variables.references(e)` |
| `e.map(new PotentialVariableDeclarationFunction(name)).first()` | `Variables.declarationCandidates(e, name).findFirst().orElse(null)` |

`CtQuery#list()` returns a modifiable list, `Stream#toList()` does not. Use `collect(Collectors.toCollection(ArrayList::new))` if you modify the result.
