/*
 * [New BSD License]
 * Copyright (c) 2011-2012, Brackit Project Team <info@brackit.org>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *     * Redistributions of source code must retain the above copyright
 *       notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above copyright
 *       notice, this list of conditions and the following disclaimer in the
 *       documentation and/or other materials provided with the distribution.
 *     * Neither the name of the Brackit Project Team nor the
 *       names of its contributors may be used to endorse or promote products
 *       derived from this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package io.brackit.query.update;

import io.brackit.query.update.json.op.PendingJsonUpdates;
import io.brackit.query.update.op.OpType;
import io.brackit.query.update.op.PendingAttributeUpdates;
import io.brackit.query.update.op.UpdateOp;
import io.brackit.query.ErrorCode;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.Una;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.node.Node;
import io.brackit.query.util.log.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Applies pending updates, deferring adjacent-text merging until all operations complete so
 * that normalization cannot consume a later operation's target. Ordinary D2 insertions merge
 * eagerly; deferral is scoped to each pending operation. Completion normalizes recorded
 * mutation boundaries rather than scanning every child of an affected parent.
 *
 * @author Sebastian Baechle
 * @author Johannes Lichtenberger
 */
public final class UpdateList {
  private static final ScopedValue<Boolean> DEFER_TEXT_NORMALIZATION = ScopedValue.newInstance();

  private static final Logger log = Logger.getLogger(UpdateList.class);

  private static final EnumSet<OpType> checkOps = EnumSet.of(OpType.RENAME,
                                                             OpType.REPLACE_NODE,
                                                             OpType.REPLACE_VALUE,
                                                             OpType.REPLACE_ELEMENT_CONTENT);

  // Updates that change only the node itself, which nobody sees if the node is deleted. Its replacement is seen:
  // replaceNode comes before delete, which then has no parent to delete the node from (XQuery Update 1.0 §3.1, §3.2.2).
  private static final EnumSet<OpType> propertyUpdateOps = EnumSet.of(OpType.RENAME,
                                                                      OpType.REPLACE_VALUE,
                                                                      OpType.REPLACE_ELEMENT_CONTENT);

  private final List<UpdateOp> ops;

  public UpdateList() {
    ops = new ArrayList<>();
  }

  public void append(UpdateOp op) {
    ops.add(op);
  }

  /** The number of pending updates of a context. */
  public static int countPending(QueryContext ctx) {
    final UpdateList updates = ctx.getUpdateList();
    return updates == null ? 0 : updates.ops.size();
  }

  /** Drops the pending updates of a context except for the first {@code count} ones. */
  public static void dropPending(QueryContext ctx, int count) {
    final UpdateList updates = ctx.getUpdateList();
    if (updates == null) {
      return;
    }
    while (updates.ops.size() > count) {
      updates.ops.removeLast();
    }
  }

  public static boolean isTextNormalizationDeferred() {
    return DEFER_TEXT_NORMALIZATION.isBound();
  }

  public void apply() throws QueryException {
    // See XQuery Update Facility 1.0: 3.2.2 upd:applyUpdates
    // First all ops are sorted according to the order of their
    // application which is determined by their type.
    // The resulting list is then checked if some ops
    // are performed twice or more on the same target node
    // Sort by the XQUF phase PRIORITY, not enum declaration order (OpType declares
    // REPLACE_NODE first, so Comparator.comparing(getType) applied replaceNode before
    // the inserts the spec runs first). List.sort is stable: source order survives
    // within a phase.
    final var orderByTypeCmp = Comparator.comparingInt((UpdateOp op) -> op.getType().getPriority());
    ops.sort(orderByTypeCmp);

    for (int i = 0, size = ops.size(); i < size; i++) {
      final var firstOperator = ops.get(i);
      if (firstOperator.getTarget() instanceof Node<?> && checkOps.contains(firstOperator.getType())) {
        for (int j = i + 1; j < ops.size(); j++) {
          final var secondOperator = ops.get(j);

          if (secondOperator.getType() != firstOperator.getType()) {
            break;
          }
          checkCompatibility(firstOperator, secondOperator);
        }
      }
    }

    final List<UpdateOp> ordered = PendingJsonUpdates.inOrder(PendingAttributeUpdates.inOrder(ops));

    // Collect all target identities marked for deletion
    final Set<Object> deletedTargetIdentities = new HashSet<>();
    for (final UpdateOp op : ops) {
      if (op.getType() == OpType.DELETE) {
        deletedTargetIdentities.add(op.getTargetIdentity());
      }
    }
    // a replaced attribute is deleted by an update of its own
    final Set<Object> replacedTargetIdentities = new HashSet<>();
    for (final UpdateOp op : ordered) {
      if (op.getType() == OpType.REPLACE_NODE) {
        replacedTargetIdentities.add(op.getTargetIdentity());
      }
    }

    final Map<Node<?>, Node<?>> textBoundaries = new HashMap<>();

    // Apply all updates, skipping property updates to deleted targets
    for (final UpdateOp op : ordered) {
      // Skip property updates to nodes that will be deleted (same target identity)
      if (propertyUpdateOps.contains(op.getType()) && deletedTargetIdentities.contains(op.getTargetIdentity())) {
        if (log.isDebugEnabled()) {
          log.debug(String.format("Skipping property update %s - target is marked for deletion", op));
        }
        continue;
      }

      if (op.getType() == OpType.DELETE && replacedTargetIdentities.contains(op.getTargetIdentity())) {
        continue;
      }

      if (log.isDebugEnabled()) {
        log.debug(String.format("Applying pending update %s", op));
      }
      Node<?> parent = null;
      Node<?> left = null;
      Node<?> right = null;
      if (op.getTarget() instanceof Node<?> target && target.getKind() != Kind.ATTRIBUTE) {
        switch (op.getType()) {
          case INSERT_INTO, INSERT_INTO_AS_LAST -> {
            parent = target;
            left = target.getLastChild();
          }
          case INSERT_INTO_AS_FIRST -> {
            parent = target;
            right = target.getFirstChild();
          }
          case INSERT_BEFORE -> {
            parent = target.getParent();
            left = target.getPreviousSibling();
            right = target;
          }
          case INSERT_AFTER -> {
            parent = target.getParent();
            left = target;
            right = target.getNextSibling();
          }
          case DELETE, REPLACE_NODE -> {
            parent = target.getParent();
            left = target.getPreviousSibling();
            right = target.getNextSibling();
          }
          case REPLACE_ELEMENT_CONTENT -> parent = target;
          case REPLACE_VALUE -> {
            if (target.getKind() == Kind.TEXT)
              textBoundaries.putIfAbsent(target, null);
          }
          default -> {
          }
        }
      }
      ScopedValue.where(DEFER_TEXT_NORMALIZATION, true).run(op::apply);
      if (parent != null) {
        collectText(textBoundaries, left != null ? left : parent.getFirstChild(), right);
      }
    }

    for (var boundary : textBoundaries.entrySet()) {
      normalizeText(boundary.getKey(), boundary.getValue());
    }
  }

  private void collectText(Map<Node<?>, Node<?>> boundaries, Node<?> first, Node<?> last) {
    Node<?> previous = null;
    for (Node<?> node = first; node != null; node = node.getNextSibling()) {
      if (node.getKind() == Kind.TEXT) {
        if (previous == null) {
          boundaries.putIfAbsent(node, null);
        } else {
          boundaries.put(node, previous);
        }
      }
      if (node.isSelfOf(last))
        break;
      previous = node;
    }
  }

  private void normalizeText(Node<?> text, Node<?> previous) {
    if (text.getParent() == null)
      return;
    while (text.getValue().stringValue().isEmpty()) {
      if (previous == null || !text.isSelfOf(previous.getNextSibling())) {
        previous = text.getPreviousSibling();
      }
      Node<?> next = text.getNextSibling();
      if (previous == null) {
        text.delete();
      } else {
        previous.deleteNextSibling();
      }
      if (next == null || next.getKind() != Kind.TEXT)
        return;
      text = next;
    }
    StringBuilder joined = null;
    Node<?> next;
    while ((next = text.getNextSibling()) != null && next.getKind() == Kind.TEXT) {
      if (joined == null) {
        joined = new StringBuilder(text.getValue().stringValue());
      }
      joined.append(next.getValue().stringValue());
      text.deleteNextSibling();
    }
    if (joined != null) {
      text.setValue(new Una(joined.toString()));
    }
  }

  private void checkCompatibility(final UpdateOp op1, final UpdateOp op2) throws QueryException {
    switch (op1.getType()) {
      case RENAME:
        if (op1.getTarget().equals(op2.getTarget())) {
          throw new QueryException(ErrorCode.ERR_UPDATE_DUPLICATE_RENAME_TARGET,
                                   "Node %s is target of more than one replace operation.",
                                   op2.getTarget());
        }
        break;
      case REPLACE_NODE:
        if (op1.getTarget().equals(op2.getTarget())) {
          throw new QueryException(ErrorCode.ERR_UPDATE_DUPLICATE_REPLACE_NODE_TARGET,
                                   "Node %s is target of more than one replace node operation.",
                                   op2.getTarget());
        }
        break;
      case REPLACE_VALUE:
        if (op1.getTarget().equals(op2.getTarget())) {
          throw new QueryException(ErrorCode.ERR_UPDATE_DUPLICATE_REPLACE_VALUE_TARGET,
                                   "Node %s is target of more than one replace value operation.",
                                   op2.getTarget());
        }
        break;
      case REPLACE_ELEMENT_CONTENT:
        if (op1.getTarget().equals(op2.getTarget())) {
          throw new QueryException(ErrorCode.ERR_UPDATE_DUPLICATE_REPLACE_VALUE_TARGET,
                                   "Node %s is target of more than one replace element content operation.",
                                   op2.getTarget());
        }
        break;
      default:
        // Do nothing.
    }
  }

  public List<UpdateOp> list() {
    return ops;
  }
}
