package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class CollectionAddAllCanBeReplacedWithConstructor<E> {
	@BeforeTemplate
	void createThenAddAll(Collection<? extends E> source) {
		List<E> list = new ArrayList<>();
		list.addAll(source);
	}

	@AfterTemplate
	void copyConstructor(Collection<? extends E> source) {
		List<E> list = new ArrayList<>(source);
	}
}
