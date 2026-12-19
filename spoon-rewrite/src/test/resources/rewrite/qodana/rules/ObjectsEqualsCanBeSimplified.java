package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Matches;
import spoon.rewrite.qodana.matchers.IsNonNullLiteral;

public class ObjectsEqualsCanBeSimplified {
	@BeforeTemplate
	boolean objectsEquals(@Matches(IsNonNullLiteral.class) Object constant, Object value) {
		return Objects.equals(constant, value);
	}

	@AfterTemplate
	boolean constantEquals(Object constant, Object value) {
		return constant.equals(value);
	}
}
