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

public class ConstantOnWrongSideOfComparison {
	@BeforeTemplate
	boolean constantFirst(@Matches(IsLiteral.class) int constant, @NotMatches(IsLiteral.class) int value) {
		return constant == value;
	}

	@AfterTemplate
	boolean constantLast(int constant, int value) {
		return value == constant;
	}
}
