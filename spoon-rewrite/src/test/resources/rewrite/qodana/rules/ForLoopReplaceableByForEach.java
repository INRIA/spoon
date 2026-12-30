package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Placeholder;

public abstract class ForLoopReplaceableByForEach<T> {
	@Placeholder
	abstract void body(T element);

	@BeforeTemplate
	void indexLoop(T[] array) {
		for (int i = 0; i < array.length; i++) {
			body(array[i]);
		}
	}

	@AfterTemplate
	void forEach(T[] array) {
		for (T element : array) {
			body(element);
		}
	}
}
