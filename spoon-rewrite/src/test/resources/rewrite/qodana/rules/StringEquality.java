package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.NotMatches;
import spoon.rewrite.qodana.matchers.IsNullLiteral;

public class StringEquality {
	@BeforeTemplate
	boolean identity(@NotMatches(IsNullLiteral.class) String a, @NotMatches(IsNullLiteral.class) String b) {
		return a == b;
	}
}
