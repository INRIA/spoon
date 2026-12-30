package spoon.rewrite.testclasses.examples;

import java.util.Map;

import spoon.rewrite.AfterTemplate;
import spoon.rewrite.BeforeTemplate;

public class MapGetOrDefault<K, V> {
	@BeforeTemplate
	V containsThenGet(Map<K, V> map, K key, V fallback) {
		return map.containsKey(key) ? map.get(key) : fallback;
	}

	@BeforeTemplate
	V notContainsThenFallback(Map<K, V> map, K key, V fallback) {
		return !map.containsKey(key) ? fallback : map.get(key);
	}

	@AfterTemplate
	V getOrDefault(Map<K, V> map, K key, V fallback) {
		return map.getOrDefault(key, fallback);
	}
}
