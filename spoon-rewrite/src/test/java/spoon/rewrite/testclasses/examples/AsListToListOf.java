package spoon.rewrite.testclasses.examples;

import java.util.Arrays;
import java.util.List;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Repeated;

public class AsListToListOf<T> {
	@BeforeTemplate
	List<T> asList(@Repeated T elements) {
		return Arrays.asList(elements);
	}

	@AfterTemplate
	List<T> listOf(@Repeated T elements) {
		return List.of(elements);
	}
}
