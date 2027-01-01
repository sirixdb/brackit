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

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.XQ;
import io.brackit.query.compiler.optimizer.walker.Walker;

/**
 * @author Sebastian Baechle
 */
public final class TopDownPipeline extends Walker {
  @Override
  protected AST visit(AST node) {
    if (node.getType() != XQ.FlowrExpr) {
      return node;
    }

    AST pipeExpr = new AST(XQ.PipeExpr);
    AST start = new AST(XQ.Start);
    start.addChild(pipeline(node, 0));
    pipeExpr.addChild(start);
    node.getParent().replaceChild(node.getChildIndex(), pipeExpr);

    return pipeExpr;
  }

  private AST pipeline(AST node, int pos) {
    AST clause = node.getChild(pos);
    switch (clause.getType()) {
      case XQ.ForClause:
        return pipelineClause(node, pos, XQ.ForBind);
      case XQ.LetClause:
        return pipelineClause(node, pos, XQ.LetBind);
      case XQ.WhereClause:
        return pipelineClause(node, pos, XQ.Selection);
      case XQ.OrderByClause:
        return pipelineClause(node, pos, XQ.OrderBy);
      case XQ.CountClause:
        return pipelineClause(node, pos, XQ.Count);
      case XQ.GroupByClause:
        return pipelineClause(node, pos, XQ.GroupBy);
      case XQ.ReturnClause:
        if (clause.getChild(0).getType() == XQ.FlowrExpr && !dependsOnItsTuples(clause.getChild(0))) {
          return pipeline(clause.getChild(0), 0);
        } else {
          AST end = new AST(XQ.End);
          end.addChild(clause.getChild(0).copyTree());
          return end;
        }
      default:
        // Reached for accepted-but-unimplemented clauses (e.g. tumbling/sliding WINDOW, which
        // the parser and analyzer pass through but no operator implements).
        throw new QueryException(ErrorCode.BIT_DYN_RT_NOT_IMPLEMENTED_YET_ERROR,
                                 "FLWOR clause is not supported by this processor (no operator implementation): %s",
                                 XQ.NAMES[clause.getType()]);
    }
  }

  /**
   * Order by, group by and count see all tuples of their own expression. In one pipeline with the outer expression they
   * would see those of all its iterations.
   */
  private static boolean dependsOnItsTuples(AST flwor) {
    for (int i = 0; i < flwor.getChildCount(); i++) {
      int type = flwor.getChild(i).getType();
      if (type == XQ.OrderByClause || type == XQ.GroupByClause || type == XQ.CountClause) {
        return true;
      }
    }
    return false;
  }

  private AST pipelineClause(AST node, int pos, int opType) {
    AST clause = node.getChild(pos);
    AST op = new AST(opType);
    for (int i = 0; i < clause.getChildCount(); i++) {
      op.addChild(clause.getChild(i).copyTree());
    }
    AST out = pipeline(node, pos + 1);
    if (out != null) {
      op.addChild(out);
    }
    return op;
  }
}
