package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;
import spoon.rewrite.Repeated;

public class EnhancedSwitchAssignment<S, R> {
	@BeforeTemplate
	void oldSwitch(S selector, @Repeated S label, @Repeated R value, R otherwise) {
		R result;
		switch (selector) {
			case label:
				result = value;
				break;
			default:
				result = otherwise;
		}
	}

	@AfterTemplate
	void switchExpression(S selector, @Repeated S label, @Repeated R value, R otherwise) {
		R result = switch (selector) {
			case label -> value;
			default -> otherwise;
		};
	}
}
