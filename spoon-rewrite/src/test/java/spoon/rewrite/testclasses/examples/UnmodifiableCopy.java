package spoon.rewrite.testclasses.examples;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class UnmodifiableCopy<E> {
	@BeforeTemplate
	List<E> wrapCopy(Collection<E> source) {
		return Collections.unmodifiableList(new ArrayList<>(source));
	}

	@AfterTemplate
	List<E> copyOf(Collection<E> source) {
		return List.copyOf(source);
	}
}
