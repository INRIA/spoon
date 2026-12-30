package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Matches;
import spoon.rewrite.Placeholder;
import spoon.rewrite.MayOptionallyUse;
import spoon.rewrite.Templates;
import spoon.rewrite.qodana.matchers.IsSideEffectFree;

public abstract class PatternVariableCanBeUsedWithElse<T> {
	@Placeholder
	abstract void body(@MayOptionallyUse T value);

	@Placeholder
	abstract void otherwise();

	@BeforeTemplate
	void castInBody(@Matches(IsSideEffectFree.class) Object o) {
		if (Templates.<T>isInstance(o)) {
			T cast = (T) o;
			body(cast);
		} else {
			otherwise();
		}
	}

	@AfterTemplate
	void patternVariable(Object o) {
		if (o instanceof T cast) {
			body(cast);
		} else {
			otherwise();
		}
	}
}
