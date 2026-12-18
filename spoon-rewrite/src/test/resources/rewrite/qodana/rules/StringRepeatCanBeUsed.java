package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Matches;
import spoon.rewrite.qodana.matchers.IsSideEffectFree;

public class StringRepeatCanBeUsed {
	@BeforeTemplate
	void appendLoop(StringBuilder sb, @Matches(IsSideEffectFree.class) String s, int n) {
		for (int i = 0; i < n; i++) {
			sb.append(s);
		}
	}

	@AfterTemplate
	void repeat(StringBuilder sb, String s, int n) {
		sb.append(s.repeat(Math.max(0, n)));
	}
}
