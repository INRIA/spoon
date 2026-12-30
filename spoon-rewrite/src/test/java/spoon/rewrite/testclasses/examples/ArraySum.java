package spoon.rewrite.testclasses.examples;

import java.util.Arrays;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class ArraySum {
	@BeforeTemplate
	int indexLoop(int[] values) {
		int sum = 0;
		for (int i = 0; i < values.length; i++) {
			sum += values[i];
		}
		return sum;
	}

	@BeforeTemplate
	int forEachLoop(int[] values) {
		int sum = 0;
		for (int value : values) {
			sum += value;
		}
		return sum;
	}

	@AfterTemplate
	int stream(int[] values) {
		return Arrays.stream(values).sum();
	}
}
