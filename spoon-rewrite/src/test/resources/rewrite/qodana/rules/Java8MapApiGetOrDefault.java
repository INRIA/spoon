package spoon.rewrite.qodana.rules;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class Java8MapApiGetOrDefault<K, V> {
	@BeforeTemplate
	V containsThenGet(Map<K, V> map, K key, V fallback) {
		return map.containsKey(key) ? map.get(key) : fallback;
	}

	@AfterTemplate
	V getOrDefault(Map<K, V> map, K key, V fallback) {
		return map.getOrDefault(key, fallback);
	}
}
