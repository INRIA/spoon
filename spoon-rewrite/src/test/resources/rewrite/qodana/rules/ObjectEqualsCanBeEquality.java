package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class ObjectEqualsCanBeEquality {
	@BeforeTemplate
	boolean classEquals(Class<?> a, Object b) {
		return a.equals(b);
	}

	@AfterTemplate
	boolean identity(Class<?> a, Object b) {
		return a == b;
	}
}
