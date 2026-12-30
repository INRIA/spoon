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

public class NonShortCircuitBooleanExpression {
	@BeforeTemplate
	boolean nonShortCircuit(boolean a, @Matches(IsSideEffectFree.class) boolean b) {
		return a & b;
	}

	@AfterTemplate
	boolean shortCircuit(boolean a, boolean b) {
		return a && b;
	}
}
