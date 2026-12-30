package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class CharsetObjectInGetBytes {
	@BeforeTemplate
	byte[] byName(String s) throws UnsupportedEncodingException {
		return s.getBytes("UTF-8");
	}

	@AfterTemplate
	byte[] byObject(String s) {
		return s.getBytes(StandardCharsets.UTF_8);
	}
}
