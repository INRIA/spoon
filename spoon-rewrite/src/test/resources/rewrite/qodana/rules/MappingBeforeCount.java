package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class MappingBeforeCount<T, R> {
	@BeforeTemplate
	long mapThenCount(Stream<T> stream, Function<? super T, ? extends R> mapper) {
		return stream.map(mapper).count();
	}

	@AfterTemplate
	long count(Stream<T> stream, Function<? super T, ? extends R> mapper) {
		return stream.count();
	}
}
