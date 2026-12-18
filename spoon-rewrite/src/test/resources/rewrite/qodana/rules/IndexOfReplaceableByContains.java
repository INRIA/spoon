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

public class IndexOfReplaceableByContains {
	@BeforeTemplate
	boolean indexOfFound(String s, String part) {
		return Templates.anyOf(s.indexOf(part) >= 0, s.indexOf(part) != -1, s.indexOf(part) > -1);
	}

	@AfterTemplate
	@AlsoNegation
	boolean contains(String s, String part) {
		return s.contains(part);
	}
}
