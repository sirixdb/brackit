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
import io.brackit.query.atomic.QNm;
import io.brackit.query.expr.ConstructedNodeBuilder;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jdm.json.UpdatableJsonItem;
import io.brackit.query.update.json.op.ReplaceArrayValueOp;
import io.brackit.query.update.json.op.ReplaceJsonItemOp;
import io.brackit.query.update.json.op.ReplaceRecordValueOp;

/**
 * @author Johannes Lichtenberger
 */
public final class ReplaceJsonValue extends ConstructedNodeBuilder implements Expr {
  private final Expr sourceExpr;

  private final Expr targetExpr;

  private final Expr recordFieldOrArrayIndex;

  private final boolean unrelated;

  public ReplaceJsonValue(Expr sourceExpr, Expr targetExpr, Expr recordFieldOrArrayIndex) {
    this(sourceExpr, targetExpr, recordFieldOrArrayIndex, false);
  }

  /** @param unrelated true if the source cannot contain an object or array that the query changes */
  public ReplaceJsonValue(Expr sourceExpr, Expr targetExpr, Expr recordFieldOrArrayIndex, boolean unrelated) {
    this.unrelated = unrelated;
    this.sourceExpr = sourceExpr;
    this.targetExpr = targetExpr;
    this.recordFieldOrArrayIndex = recordFieldOrArrayIndex;
  }

  @Override
  public Sequence evaluate(QueryContext ctx, Tuple tuple) throws QueryException {
    return evaluateToItem(ctx, tuple);
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) throws QueryException {
    final Sequence target = targetExpr.evaluate(ctx, tuple);

    // Handle direct item replacement (when no field/index is specified, e.g., sdb:select-item)
    if (recordFieldOrArrayIndex == null) {
      final UpdatableJsonItem updatable = updatableTarget(target);
      ctx.addPendingUpdate(new ReplaceJsonItemOp(updatable, sourceExpr.evaluateToItem(ctx, tuple)));
      return null;
    }

    // Standard path-based replacement (parent.field or array[index])
    final Item targetItem = JsonUpdateRules.singleTarget(target);

    if (targetItem instanceof Array array) {
      final int index = JsonUpdateRules.position(array, recordFieldOrArrayIndex, ctx, tuple);
      final Item value = sourceExpr.evaluateToItem(ctx, tuple);
      ctx.addPendingUpdate(unrelated
          ? ReplaceArrayValueOp.ofUnrelated(array, index, value)
          : new ReplaceArrayValueOp(array, index, value));
    } else if (targetItem instanceof Object object) {
      final QNm field = JsonUpdateRules.existingKey(object, recordFieldOrArrayIndex, ctx, tuple);
      final Item value = sourceExpr.evaluateToItem(ctx, tuple);
      ctx.addPendingUpdate(unrelated
          ? ReplaceRecordValueOp.ofUnrelated(object, field, value)
          : new ReplaceRecordValueOp(object, field, value));
    } else {
      throw JsonUpdateRules.wrongTarget(targetItem);
    }

    return null;
  }

  private static UpdatableJsonItem updatableTarget(Sequence target) {
    Item targetItem = null;
    if (target instanceof Item item) {
      targetItem = item;
    } else if (target != null) {
      try (Iter it = target.iterate()) {
        targetItem = it.next();
        if (targetItem != null && it.next() != null) {
          throw new QueryException(ErrorCode.ERR_UPDATE_REPLACE_TARGET_NOT_A_EATCP_NODE);
        }
      }
    }
    if (targetItem == null) {
      throw new QueryException(ErrorCode.ERR_UPDATE_INSERT_TARGET_IS_EMPTY_SEQUENCE);
    }
    if (!(targetItem instanceof UpdatableJsonItem updatable)) {
      throw new QueryException(ErrorCode.ERR_UPDATE_REPLACE_TARGET_NOT_A_EATCP_NODE,
                               "Target item does not support direct replacement: %s",
                               targetItem);
    }
    return updatable;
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
