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

public class EnhancedSwitchReturn<S, R> {
	@BeforeTemplate
	R oldSwitch(S selector, @Repeated S label, @Repeated R value, R otherwise) {
		switch (selector) {
			case label:
				return value;
			default:
				return otherwise;
		}
	}

	@AfterTemplate
	R switchExpression(S selector, @Repeated S label, @Repeated R value, R otherwise) {
		return switch (selector) {
			case label -> value;
			default -> otherwise;
		};
	}
}
