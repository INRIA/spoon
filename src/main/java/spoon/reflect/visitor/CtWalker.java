/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.reflect.visitor;

import org.jspecify.annotations.Nullable;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.path.CtRole;
import spoon.reflect.visitor.chain.CtScannerListener;
import spoon.reflect.visitor.chain.ScanningMode;
import spoon.support.Experimental;

import java.util.ArrayList;
import java.util.List;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Walks an AST in depth-first pre-order, the same order as {@link CtScanner}, and exposes the visited elements as a lazy {@link Stream}.
 * <p>
 * An optional {@link CtScannerListener} decides which subtrees are entered.
 * <p>
 * The streams are sequential. The children of an element are looked up after the element was consumed.
 * If the AST is going to be modified while it is walked, collect the elements first.
 * <pre> {@code
 * CtWalker.of(method).includingRoot(false).stream().filter(CtLocalVariable.class::isInstance).findFirst();
 * }
 * </pre>
 */
@Experimental
public final class CtWalker {

	private final CtElement root;
	private boolean includingRoot = true;
	private @Nullable CtScannerListener listener;

	private CtWalker(CtElement root) {
		this.root = root;
	}

	/**
	 * Creates a walker over the subtree of the given element.
	 *
	 * @param root the element to start from
	 * @return a new walker
	 */
	public static CtWalker of(CtElement root) {
		return new CtWalker(root);
	}

	/**
	 * Configures whether the root itself is visited.
	 *
	 * @param includingRoot true to visit the root, which is the default
	 * @return this walker
	 */
	public CtWalker includingRoot(boolean includingRoot) {
		this.includingRoot = includingRoot;
		return this;
	}

	/**
	 * Registers a listener which is notified about entered and exited elements and which can skip elements.
	 * {@link CtScannerListener#exit(CtElement)} is not called for elements which are still open when a stream is short-circuited.
	 *
	 * @param listener the listener or null for none
	 * @return this walker
	 */
	public CtWalker listener(@Nullable CtScannerListener listener) {
		this.listener = listener;
		return this;
	}

	/**
	 * Returns the visited elements.
	 *
	 * @return a lazy, sequential stream
	 */
	public Stream<CtElement> stream() {
		return StreamSupport.stream(new WalkerSpliterator(root, includingRoot, listener), false);
	}

	private record Step(@Nullable CtRole role, CtElement element, boolean isExit) {
	}

	private static final class WalkerSpliterator implements Spliterator<CtElement> {
		private final CtElement root;
		private final boolean includingRoot;
		private final @Nullable CtScannerListener listener;
		private final ChildCollector childCollector = new ChildCollector();
		private final List<Step> pending = new ArrayList<>();
		private @Nullable CtElement unexpanded;
		private boolean started;

		WalkerSpliterator(CtElement root, boolean includingRoot, @Nullable CtScannerListener listener) {
			this.root = root;
			this.includingRoot = includingRoot;
			this.listener = listener;
		}

		@Override
		public boolean tryAdvance(Consumer<? super CtElement> action) {
			if (!started) {
				start();
			}
			while (true) {
				if (unexpanded != null) {
					CtElement parent = unexpanded;
					unexpanded = null;
					childCollector.pushChildrenOf(parent, pending);
				}
				if (pending.isEmpty()) {
					return false;
				}
				if (visit(pending.remove(pending.size() - 1), action)) {
					return true;
				}
			}
		}

		private void start() {
			started = true;
			if (includingRoot) {
				pending.add(new Step(null, root, false));
			} else {
				unexpanded = root;
			}
		}

		private boolean visit(Step step, Consumer<? super CtElement> action) {
			ScanningMode mode = ScanningMode.NORMAL;
			if (listener != null) {
				if (step.isExit) {
					listener.exit(step.role, step.element);
					return false;
				}
				mode = listener.enter(step.role, step.element);
				if (mode == ScanningMode.SKIP_ALL) {
					return false;
				}
				pending.add(new Step(step.role, step.element, true));
			}
			if (mode.visitChildren) {
				unexpanded = step.element;
			}
			if (mode.visitElement) {
				action.accept(step.element);
			}
			return mode.visitElement;
		}

		@Override
		public void forEachRemaining(Consumer<? super CtElement> action) {
			if (started) {
				Spliterator.super.forEachRemaining(action);
				return;
			}
			started = true;
			EarlyTerminatingScanner<Void> scanner = new EarlyTerminatingScanner<>() {
				@Override
				protected void onElement(CtRole role, CtElement element) {
					action.accept(element);
				}
			};
			scanner.setListener(listener);
			if (includingRoot) {
				scanner.scan(root);
			} else {
				root.accept(scanner);
			}
		}

		@Override
		public @Nullable Spliterator<CtElement> trySplit() {
			return null;
		}

		@Override
		public long estimateSize() {
			return Long.MAX_VALUE;
		}

		@Override
		public int characteristics() {
			return ORDERED | NONNULL;
		}
	}

	private static final class ChildCollector extends CtScanner {
		private final List<Step> children = new ArrayList<>();

		void pushChildrenOf(CtElement parent, List<Step> stack) {
			children.clear();
			parent.accept(this);
			for (int i = children.size() - 1; i >= 0; i--) {
				stack.add(children.get(i));
			}
		}

		@Override
		public void scan(CtRole role, CtElement element) {
			if (element != null) {
				children.add(new Step(role, element, false));
			}
		}

		@Override
		public void scan(CtElement element) {
			scan(null, element);
		}
	}
}
