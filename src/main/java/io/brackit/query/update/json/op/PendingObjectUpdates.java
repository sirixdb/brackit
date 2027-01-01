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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.update.op.UpdateOp;

/**
 * The pending updates of the fields of one object. All of them name the fields of the object as it was before the
 * first update, and only the object after the last one has to have distinct keys: a key that is deleted or renamed
 * is free for an insertion or for the new name of another field.
 */
final class PendingObjectUpdates {
  private final Object target;

  private final List<UpdateOp> replacements = new ArrayList<>();

  private final Map<QNm, UpdateOp> deletions = new LinkedHashMap<>();

  private final Map<QNm, RenameRecordFieldOp> renamings = new LinkedHashMap<>();

  private final List<InsertIntoRecordOp> insertions = new ArrayList<>();

  private UpdateOp last;

  PendingObjectUpdates(Object target) {
    this.target = target;
  }

  void add(ObjectUpdateOp op) {
    switch (op) {
      case InsertIntoRecordOp insertion -> insertions.add(insertion);
      case RenameRecordFieldOp renaming -> renamings.put(renaming.getFieldName(), renaming);
      case DeleteRecordFieldOp deletion -> deletions.put(deletion.getField(), deletion);
      default -> replacements.add(op);
    }
    last = op;
  }

  /** The update of this object that comes last in the order of the kinds of updates. */
  UpdateOp last() {
    return last;
  }

  /**
   * Adds the updates in an order in which each one finds the field that it names, and no key is given to a field
   * before it is free.
   *
   * @throws QueryException JNUP0005 if two updates insert the same key, JNUP0006 if the object would have two fields
   *                        of the same name after all updates
   */
  void addInOrder(List<UpdateOp> result) {
    // The renaming of a deleted field is omitted.
    renamings.keySet().removeAll(deletions.keySet());
    final Set<QNm> used = checkKeys();
    result.addAll(replacements);
    result.addAll(deletions.values());
    addRenamings(used, result);
    result.addAll(insertions);
  }

  /** Returns all keys that the object has before or after the updates. */
  private Set<QNm> checkKeys() {
    final Set<QNm> before = new HashSet<>();
    for (final Sequence key : target.names().values()) {
      before.add((QNm) key);
    }
    final Set<QNm> after = new HashSet<>(before);
    after.removeAll(deletions.keySet());
    after.removeAll(renamings.keySet());

    final Set<QNm> inserted = new HashSet<>();
    for (final InsertIntoRecordOp insertion : insertions) {
      final Object source = insertion.getSource();
      for (int i = 0, length = source.len(); i < length; i++) {
        final QNm key = source.name(i);
        if (!inserted.add(key)) {
          throw new QueryException(ErrorCode.JSON_UPDATE_DUPLICATE_INSERT,
                                   "More than one update inserts the key '%s' into the object",
                                   key);
        }
        addKey(after, key);
      }
    }
    for (final RenameRecordFieldOp renaming : renamings.values()) {
      addKey(after, renaming.getNewFieldName());
    }
    after.addAll(before);
    return after;
  }

  private static void addKey(Set<QNm> keys, QNm key) {
    if (!keys.add(key)) {
      throw new QueryException(ErrorCode.JSON_UPDATE_DUPLICATE_KEY,
                               "The object would have two fields of the name '%s' after the updates",
                               key);
    }
  }

  /** A field gets its new name after the field that had this name; the first one of a cycle steps aside. */
  private void addRenamings(Set<QNm> used, List<UpdateOp> result) {
    while (!renamings.isEmpty()) {
      final QNm start = renamings.keySet().iterator().next();
      final Deque<UpdateOp> chain = new ArrayDeque<>();
      QNm end = start;
      for (RenameRecordFieldOp next; (next = renamings.remove(end)) != null; end = next.getNewFieldName()) {
        chain.push(next);
      }
      if (end.equals(start) && chain.size() > 1) {
        final QNm aside = unusedKey(used, start);
        final QNm newName = ((RenameRecordFieldOp) chain.removeLast()).getNewFieldName();
        result.add(new RenameRecordFieldOp(target, start, aside));
        chain.addLast(new RenameRecordFieldOp(target, aside, newName));
      }
      result.addAll(chain);
    }
  }

  private static QNm unusedKey(Set<QNm> used, QNm key) {
    String name = key.stringValue();
    do {
      name += "'";
    } while (used.contains(new QNm(name)));
    return new QNm(name);
  }
}
