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
import spoon.rewrite.Templates;
import spoon.rewrite.qodana.matchers.IsSideEffectFree;

public abstract class PatternVariableInCondition<T> {
	@Placeholder
	abstract boolean test(T value);

	@BeforeTemplate
	boolean castInCondition(@Matches(IsSideEffectFree.class) Object o) {
		return Templates.<T>isInstance(o) && test((T) o);
	}

	@AfterTemplate
	boolean patternVariable(Object o) {
		return o instanceof T cast && test(cast);
	}
}
