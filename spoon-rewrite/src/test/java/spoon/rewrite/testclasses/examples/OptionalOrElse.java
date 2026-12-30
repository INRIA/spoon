package spoon.rewrite.testclasses.examples;

import java.util.Optional;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class OptionalOrElse<T> {
	@BeforeTemplate
	T presentThenGet(Optional<T> optional, T other) {
		return optional.isPresent() ? optional.get() : other;
	}

	@BeforeTemplate
	T emptyThenOther(Optional<T> optional, T other) {
		return optional.isEmpty() ? other : optional.get();
	}

	@AfterTemplate
	T orElse(Optional<T> optional, T other) {
		return optional.orElse(other);
	}
}
