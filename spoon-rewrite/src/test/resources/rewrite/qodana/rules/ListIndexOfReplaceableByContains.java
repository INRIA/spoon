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

public class ListIndexOfReplaceableByContains {
	@BeforeTemplate
	boolean indexOfFound(List<?> list, Object o) {
		return Templates.anyOf(list.indexOf(o) >= 0, list.indexOf(o) != -1, list.indexOf(o) > -1);
	}

	@AfterTemplate
	@AlsoNegation
	boolean contains(List<?> list, Object o) {
		return list.contains(o);
	}
}
