package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class UnnecessaryCallToStringValueOf {
	@BeforeTemplate
	String concatValueOf(String s, Object o) {
		return s + String.valueOf(o);
	}

	@BeforeTemplate
	String concatValueOfInt(String s, int o) {
		return s + String.valueOf(o);
	}

	@AfterTemplate
	String concat(String s, Object o) {
		return s + o;
	}
}
