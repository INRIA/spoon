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

public class ExplicitArrayFilling {
	@BeforeTemplate
	void indexLoop(int[] array, @Matches(IsSideEffectFree.class) int value) {
		for (int i = 0; i < array.length; i++) {
			array[i] = value;
		}
	}

	@AfterTemplate
	void fill(int[] array, int value) {
		Arrays.fill(array, value);
	}
}
