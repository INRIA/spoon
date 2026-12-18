package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Templates;

public class PointlessBooleanExpression {
	@BeforeTemplate
	boolean pointless(boolean b) {
		return Templates.anyOf(b && true, true && b, b || false, false || b);
	}

	@AfterTemplate
	boolean same(boolean b) {
		return b;
	}
}
