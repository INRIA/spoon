package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.AlsoNegation;
import spoon.rewrite.Templates;

public class SizeReplaceableByIsEmpty {
	@BeforeTemplate
	boolean sizeIsZero(Collection<?> c) {
		return Templates.anyOf(c.size() == 0, 0 == c.size(), c.size() < 1);
	}

	@AfterTemplate
	@AlsoNegation
	boolean isEmpty(Collection<?> c) {
		return c.isEmpty();
	}
}
