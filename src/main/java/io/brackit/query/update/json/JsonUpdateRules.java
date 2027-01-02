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
package io.brackit.query.update.json;

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.Tuple;
import io.brackit.query.atomic.Atomic;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.IntNumeric;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.update.json.op.InsertIntoArrayOp;

/**
 * The rules that the JSON update expressions share, from the JSONiq Extension to XQuery, section "Updating
 * expressions". They are checked when the expression is evaluated, before its update becomes pending, so that an
 * error leaves the data as it was.
 */
final class JsonUpdateRules {
  private JsonUpdateRules() {
  }

  /**
   * The position in the array that a selector names. As in a lookup, it has to be an integer: casting a fraction
   * or a string would update an entry that the same path does not read.
   */
  static int position(Array array, Expr selector, QueryContext ctx, Tuple tuple) {
    return position(array, selector, ctx, tuple, array.length());
  }

  /** The position in the array before which to insert; the one after the last entry is allowed. */
  static int insertPosition(Array array, Expr selector, QueryContext ctx, Tuple tuple) {
    return position(array, selector, ctx, tuple, new Int32(Math.addExact(array.len(), 1)));
  }

  private static int position(Array array, Expr selector, QueryContext ctx, Tuple tuple, IntNumeric end) {
    final Item item = selector.evaluateToItem(ctx, tuple);
    if (!(item instanceof IntNumeric position)) {
      throw new QueryException(ErrorCode.JSON_UPDATE_SELECTOR_NOT_A_KEY_OR_POSITION,
                               "The selector of an array is not a single position: %s",
                               item);
    }
    if (position.cmp(Int32.ZERO) < 0 || position.cmp(end) >= 0) {
      throw new QueryException(ErrorCode.JSON_UPDATE_SELECTOR_NOT_RESOLVED,
                               "The array of length %s has no position %s",
                               array.length(),
                               position);
    }
    return position.intValue();
  }

  /**
   * The key that a selector names. A lookup reads an integer as the position of a field and any other atomic item
   * as its string, so an integer names no key.
   */
  static QNm key(Expr selector, QueryContext ctx, Tuple tuple) {
    final Item item = selector.evaluateToItem(ctx, tuple);
    if (item instanceof QNm key) {
      return key;
    }
    if (item instanceof Atomic key && !(item instanceof IntNumeric)) {
      return new QNm(key.stringValue());
    }
    throw new QueryException(ErrorCode.JSON_UPDATE_SELECTOR_NOT_A_KEY_OR_POSITION,
                             "The selector of an object is not a single key: %s",
                             item);
  }

  /** The key of the object that a selector names, which has to exist. */
  static QNm existingKey(Object object, Expr selector, QueryContext ctx, Tuple tuple) {
    final QNm key = key(selector, ctx, tuple);
    if (!hasKey(object, key)) {
      throw new QueryException(ErrorCode.JSON_UPDATE_SELECTOR_NOT_RESOLVED, "The object has no key '%s'", key);
    }
    return key;
  }

  /**
   * Makes an insertion pending for each item of the content. The content is read here, because the updates may change
   * the data that it comes from.
   *
   * @param position  the position before which to insert, or -1 for the end of the array
   * @param unrelated true if the content cannot contain an object or array that the query changes
   */
  static void insertItems(Array array, int position, Sequence content, boolean unrelated, QueryContext ctx) {
    if (content instanceof Item item) {
      ctx.addPendingUpdate(insertion(array, item, position, unrelated));
    } else if (content != null) {
      try (Iter it = content.iterate()) {
        for (Item item; (item = it.next()) != null;) {
          ctx.addPendingUpdate(insertion(array, item, position, unrelated));
        }
      }
    }
  }

  private static InsertIntoArrayOp insertion(Array array, Item item, int position, boolean unrelated) {
    return unrelated
        ? InsertIntoArrayOp.ofUnrelated(array, item, position)
        : new InsertIntoArrayOp(array, item, position);
  }

  private static boolean hasKey(Object object, QNm key) {
    if (object.get(key) != null) {
      return true;
    }
    // the value of an existing key may be the empty sequence
    for (int i = 0, length = object.len(); i < length; i++) {
      if (key.equals(object.name(i))) {
        return true;
      }
    }
    return false;
  }

  /** The single item of a target sequence. */
  static Item singleTarget(Sequence target) {
    if (target instanceof Item item) {
      return item;
    }
    if (target != null) {
      try (Iter it = target.iterate()) {
        final Item item = it.next();
        if (item != null && it.next() == null) {
          return item;
        }
      }
    }
    throw wrongTarget(target);
  }

  /** The error for a target that is not exactly one object or array. */
  static QueryException wrongTarget(Sequence target) {
    return new QueryException(ErrorCode.JSON_UPDATE_TARGET_NOT_AN_OBJECT_OR_ARRAY,
                              "The target of the update is not a single object or array: %s",
                              target);
  }
}
