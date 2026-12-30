package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class UnnecessaryLocalVariable<T> {
	@BeforeTemplate
	T assignThenReturn(T value) {
		T result = value;
		return result;
	}

	@AfterTemplate
	T returnValue(T value) {
		return value;
	}
}
