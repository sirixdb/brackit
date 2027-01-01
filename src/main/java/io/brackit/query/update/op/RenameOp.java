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
package io.brackit.query.update.op;

import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.StructuredItem;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Scope;
import io.brackit.query.jdm.Stream;
import io.brackit.query.jdm.node.Node;

/**
 * @author Sebastian Baechle
 */
public class RenameOp implements UpdateOp {
  private final Node<?> target;

  private final QNm name;

  public RenameOp(Node<?> target, QNm name) {
    this.target = target;
    this.name = name;
  }

  @Override
  public void apply() throws QueryException {
    apply(getTarget());
  }

  @Override
  public void apply(StructuredItem executionTarget) throws QueryException {
    Node<?> executionNode = (Node<?>) executionTarget;
    executionNode.setName(name);
    if (executionNode.getKind() == Kind.ELEMENT && name.getPrefix().isEmpty()) {
      bindDefaultNamespace(executionNode, name.getNamespaceURI());
    }
  }

  /** The default namespace of the new name holds for the element, but not for its content, which keeps its names. */
  private static void bindDefaultNamespace(Node<?> element, String uri) {
    final Scope scope = element.getScope();
    final String previous = scope == null ? uri : scope.defaultNS();
    if (previous.equals(uri)) {
      return;
    }
    for (Node<?> child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (child.getKind() == Kind.ELEMENT && !declaresDefaultNamespace(child.getScope())) {
        child.getScope().setDefaultNS(previous);
      }
    }
    scope.setDefaultNS(uri);
  }

  private static boolean declaresDefaultNamespace(Scope scope) {
    try (Stream<String> prefixes = scope.localPrefixes()) {
      for (String prefix = prefixes.next(); prefix != null; prefix = prefixes.next()) {
        if (prefix.isEmpty()) {
          return true;
        }
      }
    }
    return false;
  }

  final QNm getName() {
    return name;
  }

  @Override
  public Node<?> getTarget() {
    return target;
  }

  @Override
  public OpType getType() {
    return OpType.RENAME;
  }

  public String toString() {
    StringBuilder out = new StringBuilder();
    out.append(getType());
    out.append(" ");
    out.append(target);
    out.append(" to ");
    out.append(name);
    return out.toString();
  }
}
