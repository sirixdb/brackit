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

import java.util.ArrayList;
import java.util.List;

import io.brackit.query.atomic.QNm;
import io.brackit.query.module.Namespaces;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.XQ;

/**
 * @author Sebastian Baechle
 */
public abstract class AggFunChecker extends ScopeWalker {

  protected static final QNm FN_COUNT = new QNm(Namespaces.FN_NSURI, Namespaces.FN_PREFIX, "count");
  protected static final QNm FN_SUM = new QNm(Namespaces.FN_NSURI, Namespaces.FN_PREFIX, "sum");
  protected static final QNm FN_AVG = new QNm(Namespaces.FN_NSURI, Namespaces.FN_PREFIX, "avg");
  protected static final QNm FN_MIN = new QNm(Namespaces.FN_NSURI, Namespaces.FN_PREFIX, "min");
  protected static final QNm FN_MAX = new QNm(Namespaces.FN_NSURI, Namespaces.FN_PREFIX, "max");
  protected static final QNm[] aggFuns = new QNm[] { FN_COUNT, FN_SUM, FN_AVG, FN_MIN, FN_MAX };
  protected static final int[] aggFunMap = new int[] { XQ.CountAgg, XQ.SumAgg, XQ.AvgAgg, XQ.MinAgg, XQ.MaxAgg };

  /**
   * The references to a variable in the operators that get the tuples of the given one.
   *
   * @param nodes        the references up to the next grouping
   * @param groupedAgain whether there are others after it, which see the values of all groups and need them all
   */
  protected record References(List<AST> nodes, boolean groupedAgain) {
  }

  /** Follows the tuples also out of the input of a join, into its other parts. */
  protected static References findReferencesAfter(QNm var, AST operator) {
    List<AST> nodes = new ArrayList<>();
    int afterGrouping = collect(var, operator.getChild(operator.getChildCount() - 1), nodes, NOT_GROUPED);
    for (AST op = operator; op.getParent().getType() != XQ.PipeExpr; op = op.getParent()) {
      AST parent = op.getParent();
      if (parent.getType() == XQ.Join) {
        for (int i = op.getChildIndex() + 1; i < parent.getChildCount(); i++) {
          afterGrouping = collect(var, parent.getChild(i), nodes, afterGrouping);
        }
      }
    }
    return new References(nodes, afterGrouping == REFERENCED);
  }

  private static final int NOT_GROUPED = 0;
  private static final int GROUPED = 1;
  private static final int REFERENCED = 2;

  private static int collect(QNm var, AST node, List<AST> nodes, int state) {
    if (node.getType() == XQ.VariableRef && var.atomicCmp((QNm) node.getValue()) == 0) {
      if (state == NOT_GROUPED) {
        nodes.add(node);
        return NOT_GROUPED;
      }
      return REFERENCED;
    }
    if (state == NOT_GROUPED && node.getType() == XQ.GroupBy && node.getChild(node.getChildCount() - 2)
                                                                    .getChild(0)
                                                                    .getType() == XQ.SequenceAgg) {
      state = GROUPED;
    }
    for (int i = 0; i < node.getChildCount(); i++) {
      state = collect(var, node.getChild(i), nodes, state);
    }
    return state;
  }

  protected QNm replaceRef(AST node, QNm name) {
    node.getParent().replaceChild(node.getChildIndex(), new AST(XQ.VariableRef, name));
    return name;
  }

  /** The aggregates know nothing of the value for no items, nor of a collation. */
  protected static boolean isCallWithOneArgument(AST node) {
    return node.getType() == XQ.FunctionCall && node.getChildCount() == 1;
  }

  protected int aggFunType(int type) {
    return switch (type) {
      case XQ.CountAgg -> 0;
      case XQ.SumAgg -> 1;
      case XQ.AvgAgg -> 2;
      case XQ.MinAgg -> 3;
      case XQ.MaxAgg -> 4;
      default -> throw new RuntimeException("Unexpected aggregate function type: " + type);
    };
  }

}
