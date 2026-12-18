package spoon.rewrite;

import spoon.reflect.declaration.CtClass;

final class RewriteTestSupport {
	static final RewriteRule STRING_IS_EMPTY = RewriteRule.parse("""
			import spoon.rewrite.*;

			class IsEmpty {
			  @BeforeTemplate boolean before(String s) { return s.length() == 0; }
			  @AfterTemplate boolean after(String s) { return s.isEmpty(); }
			}""");

	private RewriteTestSupport() {
	}

	static String body(CtClass<?> type, String method) {
		return type.getMethodsByName(method).get(0).getBody().toString();
	}
}
