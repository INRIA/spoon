package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Placeholder;

public abstract class ConfusingElseBranchThrow {
	@Placeholder
	abstract void then();

	@Placeholder
	abstract void otherwise();

	@BeforeTemplate
	void throwThenElse(boolean condition, RuntimeException exception) {
		if (condition) {
			then();
			throw exception;
		} else {
			otherwise();
		}
	}

	@AfterTemplate
	void throwThenRest(boolean condition, RuntimeException exception) {
		if (condition) {
			then();
			throw exception;
		}
		otherwise();
	}
}
