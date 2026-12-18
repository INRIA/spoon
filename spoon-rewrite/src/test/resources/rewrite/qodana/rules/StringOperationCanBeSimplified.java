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

public class StringOperationCanBeSimplified {
	@BeforeTemplate
	String fullSubstring(String s) {
		return Templates.anyOf(s.substring(0), s.substring(0, s.length()));
	}

	@AfterTemplate
	String same(String s) {
		return s;
	}
}
