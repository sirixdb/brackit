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
import io.brackit.query.atomic.Una;
import io.brackit.query.module.StaticContext;
import io.brackit.query.QueryContext;
import io.brackit.query.Tuple;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.node.Node;

/**
 * @author Sebastian Baechle
 */
public class AttributeExpr extends ConstructedNodeBuilder implements Expr {
  protected final StaticContext sctx;
  protected final Expr nameExpr;
  protected final Expr[] valueExpr;
  protected final boolean appendOnly;

  /** The name that the query spells out, or null if it is computed or not allowed for an attribute. */
  protected final QNm name;

  public AttributeExpr(StaticContext sctx, Expr nameExpr, Expr[] valueExpr, boolean appendOnly) {
    this.sctx = sctx;
    this.nameExpr = nameExpr;
    this.valueExpr = valueExpr;
    this.appendOnly = appendOnly;
    this.name = nameExpr instanceof QNm qnm && isAttributeName(qnm) ? qnm : null;
  }

  @Override
  public final Sequence evaluate(QueryContext ctx, Tuple tuple) {
    return evaluateToItem(ctx, tuple);
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
    // See XQuery 3.0 3.8.3.2 Computed Attribute Constructors
    QNm name = this.name != null ? this.name : buildAttributeName(sctx, nameExpr.evaluateToItem(ctx, tuple));

    String stringValue = "";
    for (Expr e : valueExpr) {
      Sequence content = e.evaluate(ctx, tuple);
      stringValue += buildAttributeContent(content);
    }

    if (appendOnly) {
      ((Node<?>) tuple.get(tuple.getSize() - 1)).setAttribute(name, new Una(stringValue));
      return null;
    }

    Node<?> attribute = ctx.getNodeFactory().attribute(name, new Str(stringValue));
    return attribute;
  }

  @Override
  public boolean isUpdating() {
    if (nameExpr.isUpdating()) {
      return isUpdating();
    }
    for (Expr e : valueExpr) {
      if (e.isUpdating()) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean isVacuous() {
    return false;
  }

  @Override
  public String toString() {
    return "attribute";
  }
}
