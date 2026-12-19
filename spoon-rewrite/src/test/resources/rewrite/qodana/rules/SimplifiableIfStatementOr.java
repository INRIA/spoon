package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class SimplifiableIfStatementOr {
	@BeforeTemplate
	boolean ifTrueElse(boolean condition, boolean other) {
		if (condition) {
			return true;
		} else {
			return other;
		}
	}

	@BeforeTemplate
	boolean ifTrueThen(boolean condition, boolean other) {
		if (condition) {
			return true;
		}
		return other;
	}

	@AfterTemplate
	boolean or(boolean condition, boolean other) {
		return condition || other;
	}
}
