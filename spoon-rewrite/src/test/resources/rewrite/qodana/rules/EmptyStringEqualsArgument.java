package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class EmptyStringEqualsArgument {
	@BeforeTemplate
	boolean emptyEquals(String s) {
		return "".equals(s);
	}

	@AfterTemplate
	boolean nullSafeIsEmpty(String s) {
		return s != null && s.isEmpty();
	}
}
