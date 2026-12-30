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
import spoon.rewrite.qodana.matchers.IsPrimitive;

public class BoxingBoxedValue {
	@BeforeTemplate
	Integer boxAgain(@NotMatches(IsPrimitive.class) Integer value) {
		return Integer.valueOf(value);
	}

	@AfterTemplate
	Integer same(Integer value) {
		return value;
	}
}
