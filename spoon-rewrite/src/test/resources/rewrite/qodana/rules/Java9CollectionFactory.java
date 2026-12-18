package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.NotMatches;
import spoon.rewrite.Repeated;
import spoon.rewrite.qodana.matchers.IsNullLiteral;

public class Java9CollectionFactory<T> {
	@BeforeTemplate
	List<T> unmodifiableAsList(@Repeated @NotMatches(IsNullLiteral.class) T items) {
		return Collections.unmodifiableList(Arrays.asList(items));
	}

	@AfterTemplate
	List<T> listOf(@Repeated T items) {
		return List.of(items);
	}
}
