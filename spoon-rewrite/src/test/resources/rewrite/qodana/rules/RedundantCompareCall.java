package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.AlsoNegation;

public class RedundantCompareCall {
	@BeforeTemplate
	boolean compareLess(int a, int b) {
		return Integer.compare(a, b) < 0;
	}

	@AfterTemplate
	@AlsoNegation
	boolean less(int a, int b) {
		return a < b;
	}
}
