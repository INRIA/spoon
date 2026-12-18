package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class Java8ListSort<T> {
	@BeforeTemplate
	void collectionsSort(List<T> list, Comparator<? super T> comparator) {
		Collections.sort(list, comparator);
	}

	@AfterTemplate
	void listSort(List<T> list, Comparator<? super T> comparator) {
		list.sort(comparator);
	}
}
