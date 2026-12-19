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
import spoon.rewrite.qodana.matchers.IsSideEffectFree;

public class ConditionalExpressionWithIdenticalBranches<T> {
	@BeforeTemplate
	T identical(@Matches(IsSideEffectFree.class) boolean condition, T value) {
		return condition ? value : value;
	}

	@AfterTemplate
	T value(boolean condition, T value) {
		return value;
	}
}
