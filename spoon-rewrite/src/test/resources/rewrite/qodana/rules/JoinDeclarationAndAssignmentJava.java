package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class JoinDeclarationAndAssignmentJava<T> {
	@BeforeTemplate
	void declareThenAssign(T value) {
		T variable;
		variable = value;
	}

	@AfterTemplate
	void declareInitialized(T value) {
		T variable = value;
	}
}
