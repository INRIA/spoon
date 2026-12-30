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
import spoon.rewrite.qodana.matchers.IsPrimitive;

public class ObjectsEqualsOnPrimitives {
	@BeforeTemplate
	boolean objectsEquals(@Matches(IsPrimitive.class) int a, @Matches(IsPrimitive.class) int b) {
		return Objects.equals(a, b);
	}

	@AfterTemplate
	boolean identity(int a, int b) {
		return a == b;
	}
}
