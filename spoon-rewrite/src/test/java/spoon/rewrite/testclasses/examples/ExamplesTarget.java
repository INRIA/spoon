package spoon.rewrite.testclasses.examples;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public class ExamplesTarget {
	static class Box {
		int size() {
			return 0;
		}
	}

	void checkName(String name) {
		if (name == null) {
			throw new NullPointerException("name");
		}
	}

	void checkWithoutBraces(Object value) {
		if (null == value) throw new NullPointerException("value must not be null");
	}

	void checkOtherException(Object value) {
		if (value == null) {
			throw new IllegalArgumentException("value");
		}
	}

	int lookup(Map<String, Integer> counts, String word) {
		return counts.containsKey(word) ? counts.get(word) : 0;
	}

	int lookupNegated(HashMap<String, Integer> counts, String word) {
		return !counts.containsKey(word) ? -1 : counts.get(word);
	}

	int lookupOtherKey(Map<String, Integer> counts, String word, String other) {
		return counts.containsKey(word) ? counts.get(other) : 0;
	}

	Object lookupWrongFallback(Map<String, Integer> counts, String word) {
		return counts.containsKey(word) ? counts.get(word) : "missing";
	}

	int total(int[] prices) {
		int total = 0;
		for (int k = 0; k < prices.length; k++) {
			total += prices[k];
		}
		return total;
	}

	int totalForEach(int[] amounts) {
		int acc = 0;
		for (int amount : amounts) {
			acc += amount;
		}
		return acc;
	}

	int totalOfOtherArray(int[] xs, int[] ys) {
		int s = 0;
		for (int i = 0; i < xs.length; i++) {
			s += ys[i];
		}
		return s;
	}

	int totalWithOtherIndex(int[] xs, int j) {
		int s = 0;
		for (int i = 0; i < xs.length; i++) {
			s += xs[j];
		}
		return s;
	}

	void printOrder(Box order) {
		String line = order.toString();
		System.out.println(line);
	}

	List<String> names() {
		return Arrays.asList("ada", "grace", "linus");
	}

	List<Integer> single() {
		return Arrays.asList(42);
	}

	List<Object> none() {
		return Arrays.asList();
	}

	boolean hasNames(List<String> names) {
		return names.size() != 0;
	}

	boolean hasItems(Set<Integer> items) {
		return items.size() >= 1;
	}

	boolean hasEntries(Map<String, Integer> counts) {
		return counts.keySet().size() > 0;
	}

	boolean isAdmin(String role) {
		return Objects.equals("admin", role);
	}

	boolean sameRole(String role, String other) {
		return Objects.equals(role, other);
	}

	boolean emptyList(List<String> list) {
		return list.size() == 0;
	}

	boolean emptySet(Set<Integer> set) {
		return 0 == set.size();
	}

	boolean emptyCopy(List<String> list) {
		return new HashSet<>(list).size() < 1;
	}

	boolean emptyBox(Box box) {
		return box.size() == 0;
	}

	String firstOrDefault(Optional<String> first) {
		return first.isPresent() ? first.get() : "none";
	}

	String firstOrElseEmpty(Optional<String> first, String fallback) {
		return first.isEmpty() ? fallback : first.get();
	}

	boolean isAdult(int age) {
		if (age >= 18) {
			return true;
		} else {
			return false;
		}
	}

	boolean isPositive(int value) {
		if (value > 0) return true;
		return false;
	}

	boolean isNegative(int value) {
		if (value < 0) {
			return false;
		}
		return true;
	}

	boolean flagSet(boolean flag) {
		return flag == true;
	}

	boolean flagConditional(boolean a, boolean b) {
		return (a && b) ? true : false;
	}

	List<String> snapshot(List<String> names) {
		return Collections.unmodifiableList(new ArrayList<>(names));
	}

	int parse(String text) {
		return Integer.valueOf(text.trim()).intValue();
	}

	@SuppressWarnings("deprecation")
	int parseLegacy(String text) {
		return new Integer(text).intValue();
	}
}
