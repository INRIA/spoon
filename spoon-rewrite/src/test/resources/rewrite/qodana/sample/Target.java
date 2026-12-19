package spoon.rewrite.qodana.sample;

import java.io.*;
import java.nio.charset.*;
import java.util.*;
import java.util.stream.*;

public class Target {
	enum Color { RED, GREEN }

	int counter;

	int next() {
		return counter++;
	}

	boolean sizeIsEmpty(List<String> list, Set<Integer> set) {
		return list.size() == 0 && !(set.size() == 0) && set.size() != 0;
	}

	boolean stringLength(String s) {
		return s.length() == 0 || s.length() > 0;
	}

	boolean emptyEquals(String s, String t) {
		return s.equals("") || "".equals(t);
	}

	boolean simplifiableIf(int x, boolean other) {
		if (x > 0) {
			return true;
		}
		return other;
	}

	boolean literalArg(String name) {
		return name.equals("admin");
	}

	boolean nullCheckEquals(String name) {
		return name != null && name.equals("root");
	}

	boolean listIndexOf(List<String> list, String s) {
		return list.indexOf(s) >= 0 || list.indexOf(s) == -1;
	}

	boolean stringIndexOf(String text) {
		return text.indexOf("abc") != -1 && text.indexOf('c') >= 0;
	}

	boolean objectsEquals(Object o, int a, int b, Integer boxedA, Integer boxedB) {
		return Objects.equals("x", o) && Objects.equals(a, b) && Objects.equals(boxedA, boxedB);
	}

	boolean enumEquals(Color c) {
		return c.equals(Color.RED);
	}

	boolean classEquals(Object o) {
		return o.getClass().equals(String.class);
	}

	String concat(String a, String b) {
		return a.concat(b);
	}

	String toStringCalls(Object o, char[] chars, StringBuilder sb) {
		sb.append(o.toString()).append(chars.toString());
		return "o=" + o.toString();
	}

	String valueOfCalls(Object o, int i, char[] chars) {
		return "a" + String.valueOf(o) + String.valueOf(i) + String.valueOf(chars);
	}

	boolean constantFirst(int x) {
		return 5 == x;
	}

	byte[] charsets(String s) {
		Charset c = Charset.forName("UTF-8");
		try {
			return s.getBytes("UTF-8");
		} catch (UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		}
	}

	int localVariable(int a) {
		int result = a * 2;
		return result;
	}

	String joinDeclaration(String in) {
		String value;
		value = in.trim();
		return value;
	}

	int manualMin(int a, int b, double x, double y) {
		double d = x < y ? x : y;
		return a < b ? a : b;
	}

	boolean redundantCompare(int a, int b) {
		return Integer.compare(a, b) < 0 || Integer.compare(a, b) >= 0;
	}

	String substring(String s) {
		return s.substring(0) + s.substring(0, s.length());
	}

	List<String> unmodifiable(String a) {
		List<String> withNull = Collections.unmodifiableList(Arrays.asList(a, null));
		return Collections.unmodifiableList(Arrays.asList(a, "b", "c"));
	}

	void arrayFilling(int[] values, int v) {
		for (int i = 0; i < values.length; i++) {
			values[i] = v;
		}
		for (int i = 0; i < values.length; i++) {
			values[i] = i;
		}
		for (int i = 0; i < values.length; i++) {
			values[i] = next();
		}
	}

	@SuppressWarnings("removal")
	Boolean booleanConstructor(boolean b) {
		return new Boolean(b);
	}

	Integer boxing(Integer boxed, int primitive) {
		Integer p = Integer.valueOf(primitive);
		return Integer.valueOf(boxed);
	}

	long mappingBeforeCount(List<String> list) {
		return list.stream().map(String::length).count();
	}

	List<String> addAll(Set<String> source) {
		List<String> list = new ArrayList<>();
		list.addAll(source);
		return list;
	}

	InputStream ioStream(File file) throws IOException {
		return new FileInputStream(file);
	}

	void ioStreamCatch(File file) {
		try (InputStream in = new FileInputStream(file)) {
			in.read();
		} catch (FileNotFoundException e) {
			throw new UncheckedIOException(e);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	String[] toArray(List<String> names) {
		return names.toArray(new String[names.size()]);
	}

	boolean pointless(boolean b, int x) {
		return b && true || x > 0 || false;
	}

	boolean conditional(boolean c, boolean d) {
		return (c ? true : d) && (c ? d : false);
	}

	String identicalBranches(boolean c, String s) {
		String t = next() > 0 ? s : s;
		return c ? s : s;
	}

	boolean doubleNegation(boolean b) {
		return !!b;
	}

	boolean stringEquality(String a, String b) {
		return a == b || a == null;
	}

	boolean nonShortCircuit(boolean a, boolean b) {
		return a & b | a & (next() > 0);
	}

	void listSort(List<String> list) {
		Collections.sort(list, Comparator.reverseOrder());
	}

	int mapApi(Map<String, Integer> counts, String word) {
		return counts.containsKey(word) ? counts.get(word) : 0;
	}

	int compareMethod(int a, int b) {
		return a < b ? -1 : a > b ? 1 : 0;
	}

	String repeat(String s, int n) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < n; i++) {
			sb.append(s);
		}
		return sb.toString();
	}

	void forEach(String[] names) {
		for (int i = 0; i < names.length; i++) {
			System.out.println(names[i].trim());
		}
		for (int i = 0; i < names.length; i++) {
			System.out.println(i + names[i]);
		}
	}

	int patternInBody(Object o) {
		if (o instanceof String) {
			String s = (String) o;
			System.out.println(s.length());
		}
		if (o instanceof Integer) {
			Integer i = (Integer) o;
			System.out.println(i + 1);
			System.out.println(i);
		}
		return 0;
	}

	boolean patternInCondition(Object o) {
		return o instanceof String && ((String) o).isEmpty();
	}

	String oldSwitchReturn(int code) {
		switch (code) {
			case 1:
				return "one";
			case 2:
				return "two";
			default:
				return "many";
		}
	}

	String oldSwitchAssign(int code) {
		String label;
		switch (code) {
			case 1:
				label = "one";
				break;
			case 2:
				label = "two";
				break;
			default:
				label = "many";
		}
		return label;
	}

	int patternMore(Object o, List<?> raw) {
		if (o instanceof String) {
			String text = (String) o;
			System.out.println(text.length());
		} else {
			System.out.println("other");
		}
		if (raw instanceof ArrayList) {
			ArrayList<String> list = (ArrayList<String>) raw;
			System.out.println(list.size());
		}
		Object cast = o;
		return o instanceof Integer && ((Integer) o) > 0 ? 1 : 0;
	}

	void confusingElse(boolean flag, int x) {
		if (flag) {
			System.out.println("a");
			return;
		} else {
			System.out.println("b");
			int y = x + 1;
			System.out.println(y);
		}
	}

	void confusingElseConflict(boolean flag, int x) {
		if (x > 0) {
			if (flag) {
				return;
			} else {
				int y = 1;
				System.out.println(y);
			}
			int y = 2;
			System.out.println(y);
		}
	}

	void checkedThrow(boolean flag) {
		if (flag) {
			throw new IllegalStateException();
		} else {
			System.out.println("ok");
		}
	}

	String oldSwitchEnum(Color color) {
		switch (color) {
			case RED:
				return "red";
			case GREEN:
				return "green";
			default:
				return "none";
		}
	}

	String oldSwitchManyCases(String key) {
		String value;
		switch (key) {
			case "a":
				value = "1";
				break;
			case "b":
				value = "2";
				break;
			case "c":
				value = "3";
				break;
			default:
				value = "0";
		}
		return value;
	}

	String oldSwitchFallthrough(int code) {
		switch (code) {
			case 1:
			case 2:
				return "small";
			default:
				return "large";
		}
	}

	void negatedIf(boolean flag) {
		if (!flag) {
			System.out.println("off");
		} else {
			System.out.println("on");
		}
	}

	void positiveIf(boolean flag) {
		if (flag) {
			System.out.println("on");
		} else {
			System.out.println("off");
		}
	}
}
