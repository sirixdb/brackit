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

import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.util.ExprUtil;
import io.brackit.query.update.UpdateList;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.QueryExecution;
import io.brackit.query.Tuple;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Sequence;

/**
 * @author Sebastian Baechle
 */
public class TryCatchExpr implements Expr {

  public interface ErrorCatch {
    boolean matches(QNm qname);
  }

  public static class Wildcard implements ErrorCatch {
    @Override
    public boolean matches(QNm qname) {
      return true;
    }
  }

  public static class NameWildcard implements ErrorCatch {
    final String nsURI;

    public NameWildcard(String nsURI) {
      this.nsURI = nsURI;
    }

    @Override
    public boolean matches(QNm qname) {
      return (nsURI.equals(qname.getNamespaceURI()));
    }
  }

  public static class NSWildcard implements ErrorCatch {
    final String localname;

    public NSWildcard(String localname) {
      this.localname = localname;
    }

    @Override
    public boolean matches(QNm qname) {
      return (localname.equals(qname.getLocalName()));
    }
  }

  public static class Name implements ErrorCatch {
    final String localname;
    final String nsURI;

    public Name(String localname, String nsURI) {
      this.localname = localname;
      this.nsURI = nsURI;
    }

    @Override
    public boolean matches(QNm qname) {
      return ((localname.equals(qname.getLocalName())) && (nsURI.equals(qname.getNamespaceURI())));
    }
  }

  final Expr expr;
  final ErrorCatch[][] catches;
  final Expr[] handler;
  final boolean bindCode;
  final boolean bindDesc;
  final boolean bindValue;
  final boolean bindModule;
  final boolean bindLineNo;
  final boolean bindColNo;
  final int bindCount;

  public TryCatchExpr(Expr expr, ErrorCatch[][] catches, Expr[] handler, boolean bindCode, boolean bindDesc,
      boolean bindValue, boolean bindModule, boolean bindLineNo, boolean bindColNo) {
    this.expr = expr;
    this.catches = catches;
    this.handler = handler;
    this.bindCode = bindCode;
    this.bindDesc = bindDesc;
    this.bindValue = bindValue;
    this.bindModule = bindModule;
    this.bindLineNo = bindLineNo;
    this.bindColNo = bindColNo;
    int bindCount = 0;
    if (bindCode) {
      bindCount++;
    }
    if (bindDesc) {
      bindCount++;
    }
    if (bindValue) {
      bindCount++;
    }
    if (bindModule) {
      bindCount++;
    }
    if (bindLineNo) {
      bindCount++;
    }
    if (bindColNo) {
      bindCount++;
    }
    this.bindCount = bindCount;
  }

  @Override
  public Sequence evaluate(QueryContext ctx, Tuple tuple) {
    final int pendingBefore = UpdateList.countPending(ctx);
    try {
      // an error that a lazy sequence raises later could not be caught any more
      return ExprUtil.materialize(expr.evaluate(ctx, tuple));
    } catch (QueryException e) {
      UpdateList.dropPending(ctx, pendingBefore);
      return handle(ctx, tuple, e);
    } catch (StackOverflowError e) {
      UpdateList.dropPending(ctx, pendingBefore);
      return handle(ctx, tuple, QueryExecution.tooDeep(e));
    }
  }

  private Sequence handle(QueryContext ctx, Tuple tuple, QueryException e) {
    for (int i = 0; i < catches.length; i++) {
      for (int j = 0; j < catches[i].length; j++) {
        if (catches[i][j].matches(e.getCode())) {
          Tuple t = bindInfo(tuple, e);
          return handler[i].evaluate(ctx, t);
        }
      }
    }
    throw e;
  }

  private Tuple bindInfo(Tuple tuple, QueryException e) {
    Sequence[] info = new Sequence[bindCount];
    int pos = 0;
    if (bindCode) {
      info[pos++] = e.getCode();
    }
    if (bindDesc) {
      info[pos++] = new Str(e.getDescription());
    }
    if (bindValue) {
      final Object value = e.getErrorValue();
      info[pos++] = value instanceof Sequence sequence ? sequence : null;
    }
    if (bindModule) {
      info[pos++] = null;
    }
    if (bindLineNo) {
      info[pos++] = null;
    }
    if (bindColNo) {
      info[pos] = null;
    }
    return tuple.concat(info);
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
    return ExprUtil.asItem(evaluate(ctx, tuple));
  }

  @Override
  public boolean isUpdating() {
    if (expr.isUpdating()) {
      return true;
    }
    for (Expr h : handler) {
      if (h.isUpdating()) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean isVacuous() {
    return false;
  }
}
