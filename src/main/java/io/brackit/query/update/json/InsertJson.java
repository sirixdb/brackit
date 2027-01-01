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
import io.brackit.query.update.json.op.InsertIntoRecordOp;

/**
 * @author Johannes Lichtenberger
 */
public final class InsertJson implements Expr {
  private final Expr sourceExpr;

  private final Expr targetExpr;

  private final Expr positionExpr;

  private final boolean unrelated;

  public InsertJson(Expr sourceExpr, Expr targetExpr, Expr positionExpr) {
    this(sourceExpr, targetExpr, positionExpr, false);
  }

  /** @param unrelated true if the source cannot contain an object or array that the query changes */
  public InsertJson(Expr sourceExpr, Expr targetExpr, Expr positionExpr, boolean unrelated) {
    this.unrelated = unrelated;
    this.sourceExpr = sourceExpr;
    this.targetExpr = targetExpr;
    this.positionExpr = positionExpr;
  }

  @Override
  public Sequence evaluate(QueryContext ctx, Tuple tuple) {
    return evaluateToItem(ctx, tuple);
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
    insertInto(ctx, tuple);
    return null;
  }

  @Override
  public boolean isUpdating() {
    return true;
  }

  @Override
  public boolean isVacuous() {
    return false;
  }

  private void insertInto(QueryContext ctx, Tuple tuple) {
    final Item target = JsonUpdateRules.singleTarget(targetExpr.evaluate(ctx, tuple));

    if (target instanceof Object object) {
      insertInto(object, sourceExpr.evaluate(ctx, tuple), ctx);
    } else if (target instanceof Array array) {
      final int index = positionExpr == null ? -1 : JsonUpdateRules.insertPosition(array, positionExpr, ctx, tuple);
      JsonUpdateRules.insertItems(array, index, sourceExpr.evaluate(ctx, tuple), unrelated, ctx);
    } else {
      throw JsonUpdateRules.wrongTarget(target);
    }
  }

  private void insertInto(Object target, Sequence source, QueryContext ctx) {
    if (source instanceof Item item) {
      insertInto(target, item, ctx);
    } else if (source != null) {
      try (Iter it = source.iterate()) {
        Item item;
        while ((item = it.next()) != null) {
          insertInto(target, item, ctx);
        }
      }
    }
  }

  private void insertInto(Object target, Item item, QueryContext ctx) {
    if (!(item instanceof Object source)) {
      throw new QueryException(ErrorCode.JSON_UPDATE_CONTENT_NOT_AN_OBJECT,
                               "Only the fields of an object can be inserted into an object: %s",
                               item);
    }
    ctx.addPendingUpdate(new InsertIntoRecordOp(target, source, unrelated));
  }
}
