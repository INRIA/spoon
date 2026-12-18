package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class IOStreamConstructor {
	@BeforeTemplate
	InputStream constructor(File file) throws IOException {
		return new FileInputStream(file);
	}

	@AfterTemplate
	InputStream files(File file) throws IOException {
		return Files.newInputStream(file.toPath());
	}
}
