package spoon.rewrite.testclasses.examples;

import java.util.Collection;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class CollectionIsEmpty {
	@BeforeTemplate
	boolean sizeIsZero(Collection<?> collection) {
		return collection.size() == 0;
	}

	@BeforeTemplate
	boolean zeroIsSize(Collection<?> collection) {
		return 0 == collection.size();
	}

	@BeforeTemplate
	boolean sizeLessThanOne(Collection<?> collection) {
		return collection.size() < 1;
	}

	@BeforeTemplate
	boolean sizeAtMostZero(Collection<?> collection) {
		return collection.size() <= 0;
	}

	@AfterTemplate
	boolean isEmpty(Collection<?> collection) {
		return collection.isEmpty();
	}
}
