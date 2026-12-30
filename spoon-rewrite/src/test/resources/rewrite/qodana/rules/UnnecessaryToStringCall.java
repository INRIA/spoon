package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.NotMatches;
import spoon.rewrite.qodana.matchers.IsArray;

public class UnnecessaryToStringCall {
	@BeforeTemplate
	String concatToString(String s, @NotMatches(IsArray.class) Object o) {
		return s + o.toString();
	}

	@AfterTemplate
	String concat(String s, Object o) {
		return s + o;
	}
}
