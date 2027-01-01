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
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jdm.json.UpdatableJsonItem;
import io.brackit.query.update.json.op.DeleteArrayIndexOp;
import io.brackit.query.update.json.op.DeleteJsonItemOp;
import io.brackit.query.update.json.op.DeleteRecordFieldOp;

/**
 * @author Sebastian Baechle
 */
public final class DeleteJson implements Expr {
  private final Expr expr;

  private final Expr fieldOrIndex;

  public DeleteJson(Expr expr, Expr fieldOrIndex) {
    this.expr = expr;
    this.fieldOrIndex = fieldOrIndex;
  }

  @Override
  public Sequence evaluate(QueryContext ctx, Tuple tuple) {
    return evaluateToItem(ctx, tuple);
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
    Sequence result = expr.evaluate(ctx, tuple);
    boolean empty = true;

    if (result instanceof Item item) {
      empty = false;
      handleItem(ctx, item, tuple);
    } else if (result != null) {
      try (Iter it = result.iterate()) {
        Item item;
        while ((item = it.next()) != null) {
          empty = false;
          handleItem(ctx, item, tuple);
        }
      }
    }

    // A path into nothing has no target. Deleting the items of an empty sequence deletes nothing.
    if (empty && fieldOrIndex != null) {
      throw JsonUpdateRules.wrongTarget(null);
    }
    return null;
  }

  private void handleItem(QueryContext ctx, Item item, Tuple tuple) {
    // Direct item deletion (e.g., delete json sdb:select-item(...))
    if (fieldOrIndex == null) {
      if (!(item instanceof UpdatableJsonItem updatable)) {
        throw new QueryException(ErrorCode.ERR_UPDATE_DELETE_TARGET_NOT_A_NODE_SEQUENCE,
                                 "Target item for direct delete is not an updatable json item: %s",
                                 item);
      }
      ctx.addPendingUpdate(new DeleteJsonItemOp(updatable));
      return;
    }

    // Path-based deletion (e.g., delete json $obj.field or delete json $arr[idx])
    if (item instanceof Array array) {
      ctx.addPendingUpdate(new DeleteArrayIndexOp(array, JsonUpdateRules.position(array, fieldOrIndex, ctx, tuple)));
    } else if (item instanceof Object object) {
      ctx.addPendingUpdate(new DeleteRecordFieldOp(object,
                                                   JsonUpdateRules.existingKey(object, fieldOrIndex, ctx, tuple)));
    } else {
      throw JsonUpdateRules.wrongTarget(item);
    }
  }

  @Override
  public boolean isUpdating() {
    return true;
  }

  @Override
  public boolean isVacuous() {
    return false;
  }
}
