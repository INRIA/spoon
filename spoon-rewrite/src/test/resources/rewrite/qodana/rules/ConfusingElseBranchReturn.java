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

public abstract class ConfusingElseBranchReturn {
	@Placeholder
	abstract void then();

	@Placeholder
	abstract void otherwise();

	@BeforeTemplate
	void returnThenElse(boolean condition) {
		if (condition) {
			then();
			return;
		} else {
			otherwise();
		}
	}

	@AfterTemplate
	void returnThenRest(boolean condition) {
		if (condition) {
			then();
			return;
		}
		otherwise();
	}
}
