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
package io.brackit.query.update.json.op;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jdm.node.Node;
import io.brackit.query.update.op.OpType;
import io.brackit.query.update.op.UpdateOp;

/**
 * Rules of the JSONiq Extension to XQuery for the JSON updates of one pending update list, "Update primitives".
 */
public final class PendingJsonUpdates {
  private PendingJsonUpdates() {
  }

  /**
   * Checks the JSON updates and brings them into an order in which they can be applied one after the other, although
   * each one names the fields and positions as they were before the first update.
   *
   * @param ops all updates, in the order of their kinds
   * @return the updates in the order of their application
   * @throws QueryException before any of the updates has been applied: JNUP0009 for two replacements of the same
   *                        value, JNUP0010 for two renamings of the same field, JNUP0005 and JNUP0006 for two fields
   *                        of the same name in one object
   */
  public static List<UpdateOp> inOrder(List<UpdateOp> ops) {
    checkSelectors(ops, OpType.REPLACE_VALUE, ErrorCode.JSON_UPDATE_DUPLICATE_REPLACE);
    checkSelectors(ops, OpType.RENAME, ErrorCode.JSON_UPDATE_DUPLICATE_RENAME);
    final List<UpdateOp> ordered = resolvePositions(resolveKeys(ops));
    ChangedItems.copyChangedContent(ops);
    return ordered;
  }

  private static void checkSelectors(List<UpdateOp> ops, OpType type, QNm code) {
    Set<java.lang.Object> targets = null;
    for (final UpdateOp op : ops) {
      if (op.getType() == type && !(op.getTarget() instanceof Node<?>)) {
        targets = targets == null ? new HashSet<>() : targets;
        if (!targets.add(op.getTargetIdentity())) {
          throw new QueryException(code, "More than one update of the kind %s has the same target: %s", type, op);
        }
      }
    }
  }

  /** Moves the updates of each object to the place of the last of them. */
  private static List<UpdateOp> resolveKeys(List<UpdateOp> ops) {
    Map<Object, PendingObjectUpdates> byObject = null;
    for (final UpdateOp op : ops) {
      if (op instanceof ObjectUpdateOp update) {
        byObject = byObject == null ? new HashMap<>() : byObject;
        byObject.computeIfAbsent(update.getTarget(), PendingObjectUpdates::new).add(update);
      }
    }
    if (byObject == null) {
      return ops;
    }

    final List<UpdateOp> result = new ArrayList<>(ops.size());
    for (final UpdateOp op : ops) {
      if (op instanceof ObjectUpdateOp update) {
        final PendingObjectUpdates updates = byObject.get(update.getTarget());
        if (updates.last() == op) {
          updates.addInOrder(result);
        }
      } else {
        result.add(op);
      }
    }
    return result;
  }

  /**
   * The positions of all updates refer to the array as it was before the first one. Updates of one array that insert
   * or delete are therefore moved to the place of the last of them and applied from the highest position to the
   * lowest. Deletions of the same position are one deletion.
   *
   * @param ops the updates in the order of their application
   * @return the updates in an order that can be applied one after the other
   */
  private static List<UpdateOp> resolvePositions(List<UpdateOp> ops) {
    Map<Array, List<ArrayPositionOp>> byArray = null;
    for (final UpdateOp op : ops) {
      if (op instanceof ArrayPositionOp positioned && positioned.getPosition() >= 0) {
        byArray = byArray == null ? new HashMap<>() : byArray;
        byArray.computeIfAbsent(positioned.getTarget(), key -> new ArrayList<>()).add(positioned);
      }
    }
    if (byArray == null) {
      return ops;
    }

    final List<UpdateOp> result = new ArrayList<>(ops.size());
    for (final UpdateOp op : ops) {
      if (op instanceof ArrayPositionOp positioned && positioned.getPosition() >= 0) {
        final List<ArrayPositionOp> updates = byArray.get(positioned.getTarget());
        if (updates.getLast() == op) {
          addFromHighestPosition(updates, result);
        }
      } else {
        result.add(op);
      }
    }
    return result;
  }

  private static void addFromHighestPosition(List<ArrayPositionOp> updates, List<UpdateOp> result) {
    // At one position: replace, then delete the entry, then insert before it, the last insertion first. The sort is
    // stable.
    Collections.reverse(updates);
    updates.sort(Comparator.comparingInt(ArrayPositionOp::getPosition)
                           .reversed()
                           .thenComparing(op -> op instanceof InsertIntoArrayOp));
    int deleted = -1;
    for (final ArrayPositionOp op : updates) {
      if (op instanceof DeleteArrayIndexOp) {
        if (op.getPosition() == deleted) {
          continue;
        }
        deleted = op.getPosition();
      }
      result.add(op);
    }
  }
}
