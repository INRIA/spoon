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
import spoon.rewrite.NotMatches;
import spoon.rewrite.qodana.matchers.IsLiteral;
import spoon.rewrite.qodana.matchers.IsStringLiteral;

public class LiteralAsArgToStringEquals {
	@BeforeTemplate
	boolean literalAsArgument(@NotMatches(IsLiteral.class) String s, @Matches(IsStringLiteral.class) String literal) {
		return s.equals(literal);
	}

	@AfterTemplate
	boolean literalAsQualifier(String s, String literal) {
		return literal.equals(s);
	}
}
