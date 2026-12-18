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
import spoon.rewrite.Templates;
import spoon.rewrite.qodana.matchers.IsStringLiteral;

public class SimplifiableEqualsExpression {
	@BeforeTemplate
	boolean nullCheckThenEquals(String s, @Matches(IsStringLiteral.class) String literal) {
		return Templates.anyOf(s != null && s.equals(literal), s != null && literal.equals(s));
	}

	@AfterTemplate
	boolean literalEquals(String s, String literal) {
		return literal.equals(s);
	}
}
