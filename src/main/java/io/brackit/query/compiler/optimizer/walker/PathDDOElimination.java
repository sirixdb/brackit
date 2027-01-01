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
package io.brackit.query.compiler.optimizer.walker;

import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Function;
import io.brackit.query.module.StaticContext;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.XQ;

/**
 * <p>
 * This walker infers safety properties of path expressions, to reduce the need
 * for sorting and deduplicating the result of individual path steps.
 * </p>
 * <p>
 * In general, such inference rules are very complex, but this this class
 * is rather conservative and only checks for the frequent and more obvious cases.
 * </p>
 * <p>
 * For detailed theoretical information about this issue, checkout the paper of
 * Mary Fernández , Jan Hidders, Jérôme Siméon, and Roel Vercammen:
 * <em>Optimizing sorting and duplicate elimination in
 * XQuery path expressions</em>
 * </p>
 *
 * @author Sebastian Baechle
 */
public class PathDDOElimination extends Walker {

  public PathDDOElimination(StaticContext sctx) {
    super(sctx);
  }

  @Override
  protected AST visit(AST node) {
    if (node.getType() != XQ.PathExpr) {
      return node;
    }

    int stepCount = node.getChildCount();
    if (stepCount < 2) {
      // The parser hands back the step itself rather than a one-step PathExpr, so this is a node no
      // grammar production builds. There is no second step to reason about either way: leaving the
      // node alone forgoes an optimization, which is the safe half of the trade.
      return node;
    }
    // What is known of the nodes that go into a step. They are in document order without duplicates.
    boolean single = true; // at most one
    boolean separate = true; // none contains another
    // Both hold only if the path starts with at most one node; if that is not known, it is checked at runtime.
    boolean startUnknown = !isAtomicOrEmpty(node.getChild(0));

    for (int i = 1; i < stepCount; i++) {
      AST step = node.getChild(i);
      int axis = step.getType() == XQ.StepExpr ? getAxis(step) : -1;
      boolean first = i == 1;
      switch (axis) {
        case XQ.DESCENDANT, XQ.DESCENDANT_OR_SELF -> {
          if (separate && i + 1 == stepCount) {
            skipSort(step, first, startUnknown);
          }
          // be conservative: stop trying to skip DDO after a '//'
          return node;
        }
        case XQ.CHILD -> {
          if (separate) {
            skipSort(step, first, startUnknown);
          }
          single = false;
        }
        case XQ.SELF -> skipSort(step, first, separate && startUnknown);
        case XQ.ATTRIBUTE -> {
          skipSort(step, first, first && startUnknown);
          single = false;
          separate = true;
          startUnknown = false; // holds for the attributes of any nodes
        }
        case XQ.FOLLOWING_SIBLING, XQ.FOLLOWING -> {
          if (single) {
            skipSort(step, first, startUnknown);
          }
          separate = single && axis == XQ.FOLLOWING_SIBLING;
          single = false;
        }
        case XQ.PARENT -> {
          single &= !startUnknown;
          separate = single;
        }
        default -> {
          single = false;
          separate = false;
        }
      }
    }
    return node;
  }

  /** Marks a step whose result needs no sorting, if need be on a condition that is checked at runtime. */
  private static void skipSort(AST step, boolean first, boolean startUnknown) {
    step.setProperty(!startUnknown ? "skipDDO" : first ? "checkInput" : "followInput", Boolean.TRUE);
  }

  /**
   * Try to infer if this path step returns only a single item or the empty
   * sequence
   */
  private boolean isAtomicOrEmpty(AST step) {
    // TODO
    // Life would be great if we already had static typing...
    if (step.getType() == XQ.ContextItemExpr) {
      return true;
    }
    if (step.getType() == XQ.FunctionCall) {
      int childCount = step.getChildCount();
      QNm name = (QNm) step.getValue();
      Function fun = sctx.getFunctions().resolve(name, childCount);
      return fun.getSignature().getResultType().getCardinality().atMostOne();
    }
    if (step.getType() == XQ.VariableRef) {
      // TODO check if if we can derive information
      // about this variable (e.g., if for-bound)
    }
    return false;
  }

  private int getAxis(AST stepExpr) {
    return stepExpr.getChild(0).getChild(0).getType();
  }
}
