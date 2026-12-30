package spoon.rewrite.testclasses.examples;

import java.util.Collection;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.AlsoNegation;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Templates;

public class CollectionIsEmptyCompact {
	@BeforeTemplate
	boolean sizeIsZero(Collection<?> collection) {
		return Templates.anyOf(collection.size() == 0, 0 == collection.size(), collection.size() < 1, collection.size() <= 0);
	}

	@AfterTemplate
	@AlsoNegation
	boolean isEmpty(Collection<?> collection) {
		return collection.isEmpty();
	}
}
