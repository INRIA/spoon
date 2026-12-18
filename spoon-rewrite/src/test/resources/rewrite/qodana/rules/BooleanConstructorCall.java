package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class BooleanConstructorCall {
	@BeforeTemplate
	@SuppressWarnings("removal")
	Boolean construct(boolean value) {
		return new Boolean(value);
	}

	@AfterTemplate
	Boolean valueOf(boolean value) {
		return Boolean.valueOf(value);
	}
}
