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
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.array.DRArray;
import io.brackit.query.jsonitem.object.ArrayObject;
import io.brackit.query.jsonitem.object.CompactObject;
import io.brackit.query.update.op.UpdateOp;

/**
 * The objects and arrays in memory that a list of updates changes. JSONiq inserts a copy of the content. Brackit
 * inserts
 * the content itself, unless it is or contains one of these items: then it would change together with the data, and
 * could
 * end up inside of itself.
 * <p>
 * Items of a store are left out. They cannot refer to items in memory, and the store writes its own copy of what is
 * inserted into it.
 * </p>
 */
final class ChangedItems {
  // Objects, and for arrays the lists of their entries, which an array shares with its slices. Most queries change one
  // item, and comparing with it is much faster than a table, which needs the identity hash of everything it is asked for.
  private final java.lang.Object first;
  private Set<java.lang.Object> others;

  private ChangedItems(List<UpdateOp> ops) {
    first = identity(ops.getFirst().getTarget());
    for (final UpdateOp op : ops) {
      final java.lang.Object item = identity(op.getTarget());
      if (item != null && item != first) {
        others = others == null ? Collections.newSetFromMap(new IdentityHashMap<>()) : others;
        others.add(item);
      }
    }
  }

  /** Takes a copy of all contents that one of the updates would change. */
  static void copyChangedContent(List<UpdateOp> ops) {
    assert unrelatedContentIsUnrelated(ops);
    ChangedItems changed = null;
    for (final UpdateOp op : ops) {
      if (op instanceof ContentOp update && !update.isUnrelated() && identity(update.getContent()) != null) {
        if (changed == null) {
          changed = new ChangedItems(ops);
          if (changed.isEmpty()) {
            break;
          }
        }
        if (changed.isIn(update.getContent())) {
          update.setContent(copy(update.getContent()));
        }
      }
    }
  }

  /** Compares what the compiler has found out with a search. */
  private static boolean unrelatedContentIsUnrelated(List<UpdateOp> ops) {
    if (ops.isEmpty()) {
      return true;
    }
    final ChangedItems changed = new ChangedItems(ops);
    for (final UpdateOp op : ops) {
      if (op instanceof ContentOp update && update.isUnrelated() && changed.isIn(update.getContent())) {
        return false;
      }
    }
    return true;
  }

  /** True if all targets are items of a store. */
  private boolean isEmpty() {
    return first == null && others == null;
  }

  /** What two instances have in common if a change of one changes the other, or null if the value cannot change. */
  private static java.lang.Object identity(Sequence value) {
    if (value instanceof DArray array) {
      return array.values();
    }
    if (value instanceof DRArray slice) {
      return slice.sharedValues();
    }
    return value instanceof ArrayObject || value instanceof CompactObject ? value : null;
  }

  private boolean isIn(Sequence value) {
    final java.lang.Object identity = identity(value);
    if (identity == null) {
      return false;
    }
    if (identity == first || others != null && others.contains(identity)) {
      return true;
    }
    if (value instanceof Object object) {
      for (int i = 0, length = object.len(); i < length; i++) {
        if (isIn(object.value(i))) {
          return true;
        }
      }
    } else {
      // also the entries outside of a slice: they cost a copy at most
      for (final java.lang.Object entry : (List<?>) identity) {
        if (isIn((Sequence) entry)) {
          return true;
        }
      }
    }
    return false;
  }

  private static Sequence copy(Sequence value) {
    if (identity(value) == null) {
      return value;
    }
    if (value instanceof Object object) {
      final int length = object.len();
      final QNm[] names = new QNm[length];
      final Sequence[] values = new Sequence[length];
      for (int i = 0; i < length; i++) {
        names[i] = object.name(i);
        values[i] = copy(object.value(i));
      }
      return new ArrayObject(names, values);
    }
    final List<Sequence> values = new ArrayList<>(((io.brackit.query.jdm.json.Array) value).values());
    values.replaceAll(ChangedItems::copy);
    return new DArray(values);
  }
}
