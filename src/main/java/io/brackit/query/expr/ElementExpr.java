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
import io.brackit.query.module.StaticContext;
import io.brackit.query.QueryContext;
import io.brackit.query.Tuple;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.node.Node;

/**
 * @author Sebastian Baechle
 */
public class ElementExpr extends ConstructedNodeBuilder implements Expr {

  public static class NS {
    private final String prefix;
    private final String uri;

    public NS(String prefix, String uri) {
      this.prefix = prefix;
      this.uri = uri;
    }

    public String getPrefix() {
      return prefix;
    }

    public String getURI() {
      return uri;
    }
  }

  protected final StaticContext sctx;
  protected final Expr nameExpr;
  protected final NS[] namespaces;
  protected final Expr[] contentExprs;
  protected final boolean bind;
  protected final boolean appendOnly;
  protected final QNm name;

  /** Whether the element may get a default namespace from its parent that is not the one of its name. */
  private final boolean inheritsDefaultNamespace;

  /** Whether the name is in no namespace, and so is every element without a prefix around it. */
  private final boolean isWithoutNamespace;

  public ElementExpr(StaticContext sctx, Expr nameExpr, NS[] namespaces, Expr[] contentExpr, boolean bind,
      boolean appendOnly) {
    this(sctx, nameExpr, namespaces, contentExpr, bind, appendOnly, appendOnly);
  }

  public ElementExpr(StaticContext sctx, Expr nameExpr, NS[] namespaces, Expr[] contentExpr, boolean bind,
      boolean appendOnly, boolean inheritsDefaultNamespace) {
    this.inheritsDefaultNamespace = inheritsDefaultNamespace;
    this.sctx = sctx;
    this.nameExpr = nameExpr;
    this.namespaces = namespaces;
    this.contentExprs = contentExpr;
    this.bind = bind;
    this.appendOnly = appendOnly;
    this.name = (QNm) (nameExpr instanceof QNm ? nameExpr : null);
    this.isWithoutNamespace = name != null && name.getNamespaceURI().isEmpty() && !inheritsDefaultNamespace;
  }

  @Override
  public final Sequence evaluate(QueryContext ctx, Tuple tuple) {
    return evaluateToItem(ctx, tuple);
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
    // See XQuery 3.7.3.1 Computed Element Constructors
    QNm name = this.name != null ? this.name : buildElementName(sctx, nameExpr.evaluateToItem(ctx, tuple));

    final Node<?> element;

    if (appendOnly) {
      element = ((Node<?>) tuple.get(tuple.getSize() - 1)).append(Kind.ELEMENT, name, null);
    } else {
      element = ctx.getNodeFactory().element(name);
    }

    for (NS ns : namespaces) {
      String prefix = ns.getPrefix();
      String uri = ns.getURI();
      if (prefix == null) {
        element.getScope().setDefaultNS(uri);
      } else {
        element.getScope().addPrefix(prefix, uri);
      }
    }

    if (!isWithoutNamespace) {
      bindNamespace(element, name);
    }
    if (appendOnly) {
      // Appending may substitute a prefix before this element's declarations are installed.
      element.setName(name);
    }

    final Tuple t = bind ? tuple.concat(element) : tuple;

    for (final Expr contentExpr : contentExprs) {
      Sequence content = contentExpr.evaluate(ctx, t);
      buildContentSequence(ctx, ELEMENT, element, content);
    }
    return appendOnly ? null : element;
  }

  /** The namespace of the name has to be in scope of the element. */
  private void bindNamespace(Node<?> element, QNm name) {
    String nsURI = name.getNamespaceURI();
    String prefix = name.getPrefix();
    if (prefix != null && !prefix.isEmpty()) {
      if (!nsURI.equals(element.getScope().resolvePrefix(prefix))) {
        element.getScope().addPrefix(prefix, nsURI);
      }
    } else if ((inheritsDefaultNamespace || !nsURI.isEmpty()) && !nsURI.equals(element.getScope().defaultNS())) {
      element.getScope().setDefaultNS(nsURI);
    }
  }

  @Override
  public boolean isUpdating() {
    boolean updating = nameExpr.isUpdating();
    int i = 0;
    while (!updating && i < contentExprs.length) {
      updating = contentExprs[i++].isUpdating();
    }
    return updating;
  }

  @Override
  public boolean isVacuous() {
    return false;
  }

  public String toString() {
    return "element";
  }
}
