package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class SimplifiableConditionalExpressionAnd {
	@BeforeTemplate
	boolean falseBranch(boolean condition, boolean other) {
		return condition ? other : false;
	}

	@AfterTemplate
	boolean and(boolean condition, boolean other) {
		return condition && other;
	}
}
