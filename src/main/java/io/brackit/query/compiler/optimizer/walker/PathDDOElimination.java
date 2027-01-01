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
    if (node.getType() == XQ.PathExpr) {
      markSteps(node);
    }
    return node;
  }

  /** Applies the rules of <code>spec/PATH-document-order.md</code> from the first step to the last one. */
  private void markSteps(AST node) {
    // What is known of the nodes that go into a step
    boolean single = isAtomicOrEmpty(node.getChild(0)); // at most one
    boolean ordered = single; // in document order without duplicates
    boolean separate = single; // none contains another

    boolean hasDescendants = false;

    for (int i = 1; i < node.getChildCount(); i++) {
      AST step = node.getChild(i);
      int axis = step.getType() == XQ.StepExpr ? getAxis(step) : -1;
      boolean skip = switch (axis) {
        case XQ.SELF, XQ.ATTRIBUTE -> ordered;
        case XQ.CHILD, XQ.DESCENDANT, XQ.DESCENDANT_OR_SELF -> separate;
        case XQ.PARENT, XQ.ANCESTOR, XQ.ANCESTOR_OR_SELF, XQ.FOLLOWING, XQ.FOLLOWING_SIBLING, XQ.PRECEDING,
            XQ.PRECEDING_SIBLING -> single;
        default -> false;
      };
      if (skip) {
        step.setProperty("skipDDO", Boolean.TRUE);
      } else if (i == 1 && isForward(axis)) {
        // It is not known whether the path starts with one node; this is looked up before the step.
        step.setProperty("checkInput", Boolean.TRUE);
      }
      separate = switch (axis) {
        case XQ.ATTRIBUTE -> true;
        case XQ.SELF, XQ.CHILD -> separate;
        case XQ.PARENT, XQ.FOLLOWING_SIBLING, XQ.PRECEDING_SIBLING -> single;
        default -> false;
      };
      single &= axis == XQ.SELF || axis == XQ.PARENT;
      ordered = true; // what is not in order is sorted after the step
      if (hasDescendants) {
        // A search in the whole tree is not repeated if a variable with the result is used again.
        step.setProperty("keepResult", Boolean.TRUE);
      }
      hasDescendants |= axis == XQ.DESCENDANT || axis == XQ.DESCENDANT_OR_SELF;
    }
  }

  private static boolean isForward(int axis) {
    return switch (axis) {
      case XQ.SELF, XQ.CHILD, XQ.ATTRIBUTE, XQ.DESCENDANT, XQ.DESCENDANT_OR_SELF, XQ.FOLLOWING, XQ.FOLLOWING_SIBLING ->
        true;
      default -> false;
    };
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
