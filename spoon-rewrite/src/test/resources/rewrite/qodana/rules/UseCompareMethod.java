package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class UseCompareMethod {
	@BeforeTemplate
	int manualCompare(int a, int b) {
		return a < b ? -1 : a > b ? 1 : 0;
	}

	@AfterTemplate
	int compare(int a, int b) {
		return Integer.compare(a, b);
	}
}
