package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class SimplifiableConditionalExpressionOr {
	@BeforeTemplate
	boolean trueBranch(boolean condition, boolean other) {
		return condition ? true : other;
	}

	@AfterTemplate
	boolean or(boolean condition, boolean other) {
		return condition || other;
	}
}
