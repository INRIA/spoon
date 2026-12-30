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

public class UnnecessaryToStringCallInAppend {
	@BeforeTemplate
	StringBuilder appendToString(StringBuilder sb, @NotMatches(IsArray.class) Object o) {
		return sb.append(o.toString());
	}

	@AfterTemplate
	StringBuilder append(StringBuilder sb, Object o) {
		return sb.append(o);
	}
}
