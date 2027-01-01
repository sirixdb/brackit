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
package io.brackit.query.expr;

import java.util.Arrays;

import io.brackit.query.atomic.IntNumeric;
import io.brackit.query.atomic.Numeric;
import io.brackit.query.jdm.*;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.util.ExprUtil;
import io.brackit.query.ErrorCode;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.Tuple;
import io.brackit.query.jdm.json.Array;

/**
 * @author Sebastian Baechle
 * @author Johannes Lichtenberger
 */
public final class ArrayIndexSliceExpr implements Expr {
  private final Expr expr;
  private final Expr firstIndex;
  private final Expr secondIndex;
  private final Expr step;

  public ArrayIndexSliceExpr(Expr expr, Expr firstIndex, Expr secondIndex, Expr increment) {
    this.expr = expr;
    this.firstIndex = firstIndex;
    this.secondIndex = secondIndex;
    this.step = increment;
  }

  @Override
  public Sequence evaluate(QueryContext ctx, Tuple tuple) {
    final Item arrayItem = expr.evaluateToItem(ctx, tuple);
    if (arrayItem == null) {
      return null;
    }
    if (!(arrayItem instanceof Array array)) {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE,
                               "Illegal operand type '%s' where '%s' is expected",
                               arrayItem.itemType(),
                               Type.INR);
    }
    final Numeric lower = integer(firstIndex.evaluateToItem(ctx, tuple));
    final Numeric upper = integer(secondIndex.evaluateToItem(ctx, tuple));
    final Numeric stepSize = integer(step.evaluateToItem(ctx, tuple));
    final int by = stepSize == null ? 1 : toInt(stepSize);
    return switch (Integer.signum(by)) {
      case 1 -> forwards(array, lower, upper, by);
      case -1 -> backwards(array, lower, upper, by);
      default -> throw new QueryException(ErrorCode.ERR_INVALID_ARGUMENT_TYPE,
                                          "The step of an array slice must not be zero");
    };
  }

  private static Array forwards(Array array, Numeric lower, Numeric upper, int step) {
    final int length = array.len();
    final int start = lower == null ? 0 : position(lower, length, 0, length);
    final int end = upper == null ? length : position(upper, length, 0, length);
    final Item[] items = new Item[size((long) end - start, step)];
    int size = 0;
    try (Iter it = array.iterate()) {
      Item item;
      for (int i = 0; i < end && (item = it.next()) != null; i++) {
        if (i >= start && (i - start) % step == 0) {
          items[size++] = item;
        }
      }
    }
    return new DArray(Arrays.asList(items));
  }

  private static Array backwards(Array array, Numeric lower, Numeric upper, int step) {
    final int length = array.len();
    final int start = lower == null ? length - 1 : position(lower, length, -1, length - 1);
    final int end = upper == null ? -1 : position(upper, length, -1, length);
    final Item[] items = new Item[size((long) start - end, -(long) step)];
    for (int i = 0; i < items.length; i++) {
      items[i] = ExprUtil.asItem(array.at((int) (start + (long) i * step)));
    }
    return new DArray(Arrays.asList(items));
  }

  /** The number of steps that fit into a distance, which is negative if the bounds are the wrong way round. */
  private static int size(long distance, long step) {
    return distance > 0 ? (int) ((distance - 1) / step) + 1 : 0;
  }

  /** The position that a bound stands for: a negative one counts from the end, and no position is out of bounds. */
  private static int position(Numeric bound, int length, int min, int max) {
    final long index = toInt(bound);
    return Math.clamp(index < 0 ? index + length : index, min, max);
  }

  /** The value, or the closest int: the cast of a double saturates. */
  private static int toInt(Numeric number) {
    return (int) number.doubleValue();
  }

  private static Numeric integer(Item item) {
    if (item == null) {
      return null;
    }
    if (!(item instanceof IntNumeric number)) {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE,
                               "Illegal operand type '%s' where '%s' is expected",
                               item.itemType(),
                               Type.INR);
    }
    return number;
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
    return (Item) evaluate(ctx, tuple);
  }

  @Override
  public boolean isUpdating() {
    return expr.isUpdating() || firstIndex.isUpdating() || secondIndex.isUpdating();
  }

  @Override
  public boolean isVacuous() {
    return false;
  }
}
