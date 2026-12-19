package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class CallToStringConcatCanBeReplacedByOperator {
	@BeforeTemplate
	String concat(String a, String b) {
		return a.concat(b);
	}

	@AfterTemplate
	String plus(String a, String b) {
		return a + b;
	}
}
