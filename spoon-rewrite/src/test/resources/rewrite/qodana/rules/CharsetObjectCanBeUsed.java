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

public class CharsetObjectCanBeUsed {
	@BeforeTemplate
	Charset forName() {
		return Charset.forName(Templates.anyOf("UTF-8", "utf-8", "UTF8"));
	}

	@AfterTemplate
	Charset constant() {
		return StandardCharsets.UTF_8;
	}
}
