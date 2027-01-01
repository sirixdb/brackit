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
package io.brackit.query.compiler.optimizer.walker.topdown;

import static io.brackit.query.compiler.XQ.TypedVariableBinding;
import static io.brackit.query.compiler.XQ.Variable;

import java.util.List;

import io.brackit.query.atomic.Bool;
import io.brackit.query.atomic.QNm;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.XQ;
import io.brackit.query.compiler.optimizer.walker.Walker;

/**
 * @author Sebastian Baechle
 */
public final class TrivialLeftJoinRemoval extends Walker {

  private int checkVar;

  private QNm createCheckVarName() {
    return new QNm("_lcheck;" + (checkVar++));
  }

  @Override
  protected AST visit(AST join) {
    if (join.getType() != XQ.Join || !join.checkProperty("leftJoin")) {
      return join;
    }

    AST leftIn = join.getChild(0).getChild(0);
    AST rightIn = join.getChild(1).getChild(0);
    if ((leftIn.getType() != XQ.End) || (!constTrueJoinKey(leftIn.getChild(0))) || (!constTrueJoinKey(findEnd(rightIn)
                                                                                                                      .getChild(0)))) {
      return join;
    }

    @SuppressWarnings("unchecked") List<QNm> check = (List<QNm>) join.getProperty("check");

    QNm checkVar = createCheckVarName();
    AST count = new AST(XQ.Count);
    AST runVarBinding = new AST(TypedVariableBinding);
    runVarBinding.addChild(new AST(Variable, checkVar));
    count.addChild(runVarBinding);
    if (check != null) {
      count.setProperty("check", check);
    }

    AST appendTo = copyPipeline(count, rightIn);
    appendTo = copyPipeline(appendTo, join.getChild(2).getChild(0));
    AST end = new AST(XQ.End);
    appendTo.addChild(end);
    IterationChecks.add(count.getLastChild(), check == null ? 0 : check.size(), checkVar);
    appendTo.replaceChild(end.getChildIndex(), join.getChild(3).copyTree());

    AST parent = join.getParent();
    parent.replaceChild(join.getChildIndex(), count);
    return parent;
  }

  private AST copyPipeline(AST parent, AST node) {
    while (node.getType() != XQ.End) {
      AST tmp = node.copy();
      for (int i = 0; i < node.getChildCount() - 1; i++) {
        tmp.addChild(node.getChild(i).copyTree());
      }
      parent.addChild(tmp);
      parent = tmp;
      node = node.getLastChild();
    }
    return parent;
  }

  private AST findEnd(AST node) {
    AST tmp = node;
    while (tmp.getType() != XQ.End) {
      tmp = tmp.getLastChild();
    }
    return tmp;
  }

  private boolean constTrueJoinKey(AST joinKey) {
    return joinKey.getType() == XQ.Bool && ((Bool) joinKey.getValue()).bool;
  }
}
