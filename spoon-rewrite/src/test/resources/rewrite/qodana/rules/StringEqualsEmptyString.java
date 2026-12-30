package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class StringEqualsEmptyString {
	@BeforeTemplate
	boolean equalsEmpty(String s) {
		return s.equals("");
	}

	@AfterTemplate
	boolean isEmpty(String s) {
		return s.isEmpty();
	}
}
