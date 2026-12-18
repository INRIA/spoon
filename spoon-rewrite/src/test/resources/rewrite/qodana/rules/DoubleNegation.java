package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class DoubleNegation {
	@BeforeTemplate
	boolean twice(boolean b) {
		return !!b;
	}

	@AfterTemplate
	boolean once(boolean b) {
		return b;
	}
}
