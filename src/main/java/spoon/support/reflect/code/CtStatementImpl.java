/*
 * SPDX-License-Identifier: (MIT OR CECILL-C)
 *
 * Copyright (C) 2006-2023 INRIA and contributors
 *
 * Spoon is available either under the terms of the MIT License (see LICENSE-MIT.txt) or the Cecill-C License (see LICENSE-CECILL-C.txt). You as the user are entitled to choose the terms under which to adopt Spoon.
 */
package spoon.support.reflect.code;

import spoon.SpoonException;
import spoon.reflect.annotations.MetamodelPropertyField;
import spoon.reflect.code.CtBlock;
import spoon.reflect.code.CtCase;
import spoon.reflect.code.CtComment;
import spoon.reflect.code.CtIf;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.code.CtLoop;
import spoon.reflect.code.CtStatement;
import spoon.reflect.code.CtStatementList;
import spoon.reflect.code.CtSwitch;
import spoon.reflect.declaration.CtConstructor;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.declaration.CtExecutable;
import spoon.reflect.declaration.ParentNotInitializedException;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.visitor.CtInheritanceScanner;

import java.util.ArrayList;
import java.util.List;

import static spoon.reflect.path.CtRole.LABEL;

public abstract class CtStatementImpl extends CtCodeElementImpl implements CtStatement {
	private static final long serialVersionUID = 1L;

	public static void insertAfter(CtStatement target, CtStatement statement)
	throws ParentNotInitializedException {
		CtStatementList sts = target.getFactory().Core().createStatementList();
		sts.addStatement(statement);
		insertAfter(target, sts);
	}

	public static void insertAfter(CtStatement target, CtStatementList statements)
	throws ParentNotInitializedException {
		if (insertRelativeToAttachedComment(target, statements, InsertType.AFTER)) {
			return;
		}
		CtElement e = target.getParent();
		if (e instanceof CtExecutable) {
			throw new RuntimeException("cannot insert in this context (use insertEnd?)");
		}

		new InsertVisitor(target, statements, InsertType.AFTER).scan(e);
	}

	/** insert `statement` just before target */
	public static void insertBefore(CtStatement target, CtStatement statement)
	throws ParentNotInitializedException {
		CtStatementList sts = target.getFactory().Core().createStatementList();
		sts.addStatement(statement);
		insertBefore(target, sts);
	}

	/** inserts all statements of `statementsToBeInserted` just before `target` */
	public static void insertBefore(CtStatement target, CtStatementList statementsToBeInserted)
	throws ParentNotInitializedException {
		if (insertRelativeToAttachedComment(target, statementsToBeInserted, InsertType.BEFORE)) {
			return;
		}
		CtElement targetParent = target.getParent();
		if (targetParent instanceof CtExecutable) {
			throw new SpoonException("cannot insert in this context (use insertEnd?)");
		}
		if (target.getParent(CtConstructor.class) != null) {
			if (target instanceof CtInvocation && ((CtInvocation<?>) target).getExecutable().getSimpleName().startsWith(CtExecutableReference.CONSTRUCTOR_NAME)) {
				throw new SpoonException("cannot insert a statement before a super or this invocation.");
			}
		}
		new InsertVisitor(target, statementsToBeInserted, InsertType.BEFORE).scan(targetParent);
	}

	/**
	 * Handles insertion relative to a comment that is attached to another element, that is, a
	 * comment contained in {@code target.getParent().getComments()} instead of being a statement
	 * of a block. Such a comment has no position in a statement list, so the {@link InsertVisitor}
	 * cannot place anything relative to it: it would silently do nothing or throw, depending on
	 * the type of the element the comment is attached to.
	 *
	 * <p>Inserted comments become comments of the same element, just before or after the target
	 * comment. Inserted statements are placed just before the element the comment is attached to,
	 * and the comments that must stay before them (the target comment itself when inserting after
	 * it, and any comment preceding it) are moved to the first inserted statement, so that the
	 * printed order of comments and statements is preserved.
	 *
	 * @return {@code true} if {@code target} is an attached comment and the insertion was done,
	 * {@code false} if the regular insertion should be used
	 */
	private static boolean insertRelativeToAttachedComment(CtStatement target, CtStatementList statementsToBeInserted, InsertType insertType) {
		if (!(target instanceof CtComment)) {
			return false;
		}
		CtElement parent = target.getParent();
		if (parent == null) {
			return false;
		}
		List<CtComment> parentComments = parent.getComments();
		int targetIndex = indexOfReference(parentComments, target);
		if (targetIndex < 0) {
			// the comment is a statement of a block (or similar), the regular insertion applies
			return false;
		}
		List<CtStatement> toInsert = new ArrayList<>(statementsToBeInserted.getStatements());
		if (toInsert.isEmpty()) {
			return true;
		}
		boolean onlyComments = toInsert.stream().allMatch(statement -> statement instanceof CtComment);
		if (!onlyComments && !(parent instanceof CtStatement)) {
			throw new SpoonException("cannot insert a statement before or after a comment that is not attached to a statement");
		}
		if (!onlyComments && parent instanceof CtComment) {
			throw new SpoonException("cannot insert a statement before or after a comment that is attached to another comment");
		}
		//remove statements from the `statementsToBeInserted` before they are added to spoon model
		//note: one element MUST NOT be part of two models.
		statementsToBeInserted.setStatements(null);
		if (onlyComments) {
			List<CtComment> newComments = new ArrayList<>(parentComments);
			int insertionIndex = insertType == InsertType.BEFORE ? targetIndex : targetIndex + 1;
			for (CtStatement statement : toInsert) {
				newComments.add(insertionIndex++, (CtComment) statement);
			}
			setComments(parent, newComments);
			return true;
		}
		int firstKeptComment = insertType == InsertType.BEFORE ? targetIndex : targetIndex + 1;
		List<CtComment> movedComments = new ArrayList<>(parentComments.subList(0, firstKeptComment));
		List<CtComment> remainingComments = new ArrayList<>(parentComments.subList(firstKeptComment, parentComments.size()));
		List<CtStatement> statements = new ArrayList<>();
		List<List<CtComment>> commentsBeforeStatement = new ArrayList<>();
		List<CtComment> pendingComments = new ArrayList<>();
		for (CtStatement statement : toInsert) {
			if (statement instanceof CtComment) {
				pendingComments.add((CtComment) statement);
			} else {
				statements.add(statement);
				commentsBeforeStatement.add(pendingComments);
				pendingComments = new ArrayList<>();
			}
		}
		List<CtComment> trailingComments = pendingComments;
		CtStatementList statementList = target.getFactory().Core().createStatementList();
		for (CtStatement statement : statements) {
			statementList.addStatement(statement);
		}
		// insert the statements first, so that a failure here leaves the comments untouched
		insertBefore((CtStatement) parent, statementList);
		List<CtComment> newParentComments = new ArrayList<>(trailingComments);
		newParentComments.addAll(remainingComments);
		setComments(parent, newParentComments);
		for (int i = 0; i < statements.size(); i++) {
			List<CtComment> newComments = new ArrayList<>();
			if (i == 0) {
				newComments.addAll(movedComments);
			}
			newComments.addAll(commentsBeforeStatement.get(i));
			newComments.addAll(statements.get(i).getComments());
			setComments(statements.get(i), newComments);
		}
		return true;
	}

	private static int indexOfReference(List<? extends CtElement> elements, CtElement target) {
		for (int i = 0; i < elements.size(); i++) {
			if (elements.get(i) == target) {
				return i;
			}
		}
		return -1;
	}

	private static void setComments(CtElement element, List<CtComment> comments) {
		List<CtComment> currentComments = element.getComments();
		if (currentComments.size() == comments.size()) {
			boolean unchanged = true;
			for (int i = 0; i < comments.size(); i++) {
				if (currentComments.get(i) != comments.get(i)) {
					unchanged = false;
					break;
				}
			}
			if (unchanged) {
				return;
			}
		}
		if (comments.isEmpty()) {
			// setComments with an empty list does not notify the model change listener
			for (CtComment comment : new ArrayList<>(currentComments)) {
				element.removeComment(comment);
			}
		} else {
			element.setComments(comments);
		}
	}

	private static class InsertVisitor extends CtInheritanceScanner {
		private final CtStatement target;
		private final CtStatementList statementsToBeInserted;
		private final InsertType insertType;

		InsertVisitor(CtStatement target, CtStatementList statementsToBeInserted, InsertType insertType) {
			this.target = target;
			this.statementsToBeInserted = statementsToBeInserted;
			this.insertType = insertType;
		}

		@Override
		public <R> void visitCtBlock(CtBlock<R> e) {
			super.visitCtBlock(e);

			insertType.insertFromFirstStatement(e, target, statementsToBeInserted);
		}

		@Override
		public void visitCtIf(CtIf e) {
			super.visitCtIf(e);

			boolean inThen = true;
			CtStatement stat = e.getThenStatement();
			if (stat != target) {
				stat = e.getElseStatement();
				inThen = false;
			}
			if (stat != target) {
				throw new IllegalArgumentException("should not happen");
			}
			if (stat instanceof CtBlock) {
				insertType.insert((CtBlock<?>) stat, statementsToBeInserted);
			} else {
				CtBlock<?> block = insertNewBlock(stat);
				if (inThen) {
					e.setThenStatement(block);
				} else {
					e.setElseStatement(block);
				}
			}
		}

		@Override
		public <E> void visitCtSwitch(CtSwitch<E> e) {
			super.visitCtSwitch(e);

			for (CtStatement s : statementsToBeInserted) {
				if (!(s instanceof CtCase)) {
					throw new RuntimeException("cannot insert something that is not case in a switch");
				}
			}

			e.setCases(insertType.insertFromLastStatement(e.getCases(), target, statementsToBeInserted));
		}

		@Override
		public <E> void visitCtCase(CtCase<E> e) {
			super.visitCtCase(e);

			target.setParent(e);
			e.setStatements(insertType.insertFromLastStatement(e.getStatements(), target, statementsToBeInserted));
		}

		@Override
		public void scanCtLoop(CtLoop loop) {
			super.scanCtLoop(loop);

			CtStatement stat = loop.getBody();
			if (stat instanceof CtBlock) {
				insertType.insert((CtBlock<?>) stat, statementsToBeInserted);
			} else {
				CtBlock<?> block = insertNewBlock(stat);
				target.setParent(block);
				loop.setBody(block);
			}
		}

		private CtBlock<?> insertNewBlock(CtStatement stat) {
			CtBlock<?> block = target.getFactory().Core().createBlock();
			block.addStatement(stat);
			insertType.insertFromFirstStatement(block, target, statementsToBeInserted);
			return block;
		}
	}

	private enum InsertType {
		BEFORE {
			@Override
			void insert(CtBlock<?> block, CtStatementList statementsToBeInserted) {
				block.insertBegin(statementsToBeInserted);
			}

			@Override
			void insertFromFirstStatement(CtBlock<?> block, CtStatement target, CtStatementList statementsToBeInserted) {
				final List<CtStatement> copy = new ArrayList<>(block.getStatements());
				int indexOfTargetElement = indexOfReference(block.getStatements(), target);
				for (CtStatement ctStatement : statementsToBeInserted) {
					copy.add(indexOfTargetElement++, ctStatement);
				}
				//remove statements from the `statementsToBeInserted` before they are added to spoon model
				//note: one element MUST NOT be part of two models.
				statementsToBeInserted.setStatements(null);
				block.setStatements(copy);
			}

			@Override
			<T extends CtElement> List<T> insertFromLastStatement(List<T> statements, CtStatement target, CtStatementList statementsToBeInserted) {
				final List<T> copy = new ArrayList<>(statements);
				int indexOfTargetElement = indexOfReference(statements, target);
				for (int j = statementsToBeInserted.getStatements().size() - 1; j >= 0; j--) {
					copy.add(indexOfTargetElement, (T) statementsToBeInserted.getStatements().get(j));
				}
				//remove statements from the `statementsToBeInserted` before they are added to spoon model
				//note: one element MUST NOT be part of two models.
				statementsToBeInserted.setStatements(null);
				return copy;
			}
		},
		AFTER {
			@Override
			void insert(CtBlock<?> block, CtStatementList statementsToBeInserted) {
				block.insertEnd(statementsToBeInserted);
			}

			@Override
			void insertFromFirstStatement(CtBlock<?> block, CtStatement target, CtStatementList statementsToBeInserted) {
				final List<CtStatement> copy = new ArrayList<>(block.getStatements());
				int indexOfTargetElement = indexOfReference(block.getStatements(), target);
				for (CtStatement s : statementsToBeInserted) {
					copy.add(++indexOfTargetElement, s);
				}
				//remove statements from the `statementsToBeInserted` before they are added to spoon model
				//note: one element MUST NOT be part of two models.
				statementsToBeInserted.setStatements(null);
				block.setStatements(copy);
			}

			@Override
			<T extends CtElement> List<T> insertFromLastStatement(List<T> statements, CtStatement target, CtStatementList statementsToBeInserted) {
				final List<T> copy = new ArrayList<>(statements);
				int indexOfTargetElement = indexOfReference(copy, target) + 1;
				for (int j = statementsToBeInserted.getStatements().size() - 1; j >= 0; j--) {
					copy.add(indexOfTargetElement, (T) statementsToBeInserted.getStatements().get(j));
				}
				//remove statements from the `statementsToBeInserted` before they are added to spoon model
				//note: one element MUST NOT be part of two models.
				statementsToBeInserted.setStatements(null);
				return copy;
			}
		};

		public int indexOfReference(List statements, CtElement target) {
			int indexOfTargetElement = -1;
			// check the reference not the equality
			for (int i = 0; i < statements.size(); i++) {
				if (statements.get(i) == target) {
					indexOfTargetElement = i;
					break;
				}
			}
			return indexOfTargetElement;
		}
		abstract void insert(CtBlock<?> block, CtStatementList statementsToBeInserted);
		abstract void insertFromFirstStatement(CtBlock<?> block, CtStatement target, CtStatementList statementsToBeInserted);
		abstract <T extends CtElement> List<T> insertFromLastStatement(List<T> statements, CtStatement target, CtStatementList statementsToBeInserted);
	}

	@Override
	public <T extends CtStatement> T insertBefore(CtStatement statement) throws ParentNotInitializedException {
		insertBefore(this, statement);
		return (T) this;
	}

	@Override
	public <T extends CtStatement> T insertBefore(CtStatementList statements) throws ParentNotInitializedException {
		insertBefore(this, statements);
		return (T) this;
	}

	@Override
	public <T extends CtStatement> T insertAfter(CtStatement statement) throws ParentNotInitializedException {
		insertAfter(this, statement);
		return (T) this;
	}

	@Override
	public <T extends CtStatement> T insertAfter(CtStatementList statements) throws ParentNotInitializedException {
		insertAfter(this, statements);
		return (T) this;
	}

	@MetamodelPropertyField(role = LABEL)
	String label;

	@Override
	public String getLabel() {
		return label;
	}

	@Override
	public <T extends CtStatement> T setLabel(String label) {
		getFactory().getEnvironment().getModelChangeListener().onObjectUpdate(this, LABEL, label, this.label);
		this.label = label;
		return (T) this;
	}

	@Override
	public CtStatement clone() {
		return (CtStatement) super.clone();
	}
}
