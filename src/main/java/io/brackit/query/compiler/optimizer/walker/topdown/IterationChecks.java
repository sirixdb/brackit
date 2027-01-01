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
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.XQ;

/**
 * The check variables of an operator number the iterations of the enclosing expressions whose tuples go through it. An
 * operator that has one must keep each iteration alive, if need be with one tuple whose check variable is empty.
 */
final class IterationChecks {
  private IterationChecks() {
  }

  /**
   * Adds a check variable to all operators of a pipeline behind the given enclosing ones. The left input of a join
   * belongs to the pipeline, and its output, too, which {@link PullEvaluation} marks with the variables of the join;
   * the
   * right input is a pipeline of its own. A join must keep an iteration for which it has no match.
   */
  static void add(AST operator, List<QNm> enclosing, QNm checkVar) {
    for (AST op = operator; op.getType() != XQ.End; op = op.getLastChild()) {
      if (op.getType() == XQ.Start || op.checkProperty(JoinGroupDemarcation.RUNS_ON)) {
        continue;
      }
      List<QNm> checks = new ArrayList<>(enclosing);
      checks.add(checkVar);
      for (QNm nested : checks(op)) {
        if (!enclosing.contains(nested)) {
          checks.add(nested);
        }
      }
      op.setProperty("check", checks);
      if (op.getType() == XQ.Join) {
        op.setProperty("leftJoin", Boolean.TRUE);
        add(op.getChild(0), enclosing, checkVar);
      }
    }
  }

  @SuppressWarnings("unchecked")
  static List<QNm> checks(AST operator) {
    List<QNm> checks = (List<QNm>) operator.getProperty("check");
    return checks == null ? List.of() : checks;
  }
}
