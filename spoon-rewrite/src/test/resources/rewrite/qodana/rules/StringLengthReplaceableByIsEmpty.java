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
import spoon.rewrite.Templates;

public class StringLengthReplaceableByIsEmpty {
	@BeforeTemplate
	boolean lengthIsZero(String s) {
		return Templates.anyOf(s.length() == 0, 0 == s.length(), s.length() < 1);
	}

	@AfterTemplate
	@AlsoNegation
	boolean isEmpty(String s) {
		return s.isEmpty();
	}
}
