package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Templates;

public class ManualMinCalculation {
	@BeforeTemplate
	int conditional(int a, int b) {
		return Templates.anyOf(a < b ? a : b, a <= b ? a : b, b > a ? a : b, b >= a ? a : b);
	}

	@AfterTemplate
	int min(int a, int b) {
		return Math.min(a, b);
	}
}
