package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class ToArrayCallWithZeroLengthArrayArgument {
	@BeforeTemplate
	String[] presized(Collection<String> c) {
		return c.toArray(new String[c.size()]);
	}

	@AfterTemplate
	String[] zeroLength(Collection<String> c) {
		return c.toArray(new String[0]);
	}
}
