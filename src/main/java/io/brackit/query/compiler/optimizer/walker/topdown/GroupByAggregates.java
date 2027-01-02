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

import java.util.List;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.BrackitQueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.Query;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.Bits;
import io.brackit.query.compiler.CompileChain;
import io.brackit.query.compiler.XQ;
import io.brackit.query.compiler.optimizer.DefaultOptimizer;
import io.brackit.query.compiler.optimizer.Optimizer;
import io.brackit.query.compiler.optimizer.TopDownOptimizer;

import java.util.Map;

/**
 * @author Sebastian Baechle
 */
public final class GroupByAggregates extends AggFunChecker {

  @Override
  protected AST visit(AST node) {
    if (node.getType() != XQ.GroupBy) {
      return node;
    }

    if (node.getChildCount() < 2) {
      // The grouping spec and the default aggregate are what a GroupBy is made of; without both
      // there is no default to read and no position to insert an aggregate spec at.
      return node;
    }

    AST dftAgg = node.getChild(node.getChildCount() - 2);
    AST dftAggType = dftAgg.getChild(0);
    if (dftAggType.getType() == XQ.SequenceAgg) {
      // Switch to aggregate type "single" as new default.
      // This reduces the grouping overhead for variables
      // which are not accessed at all.
      dftAgg.replaceChild(0, new AST(XQ.SingleAgg));
    } else {
      // There's already a specialized aggregation type in place.
      // It seems unlikely that further optimization is necessary
      // so just exit the rule.
      return node;
    }

    // Define the substitute aggregate bindings
    // only for those non-grouping variables, which are really
    // referenced after the grouping.
    List<?> own = (List<?>) node.getProperty(LetBindToLeftJoin.OWN_VARIABLES);
    for (Var var : findScope(node).localBindings()) {
      if (own != null && !own.contains(var.var)) {
        continue; // a variable of the enclosing expression
      }
      AST aggSpec = findAggSpec(node, var);
      if (aggSpec == null) {
        aggSpec = addAggSpec(node, var);
      }
      References refs = findReferencesAfter(var.var, node);
      if (refs.groupedAgain() || !refs.nodes().isEmpty()) {
        // variable is referenced; introduce
        // specialized bindings
        introduceAggBindings(aggSpec, var, refs);
      } else {
        // variable is not referenced; remove
        // specific aggregate spec
        // node.deleteChild(aggSpec.getChildIndex());
      }
    }
    snapshot();

    return node;
  }

  private AST addAggSpec(AST node, Var var) {
    AST aggSpec = new AST(XQ.AggregateSpec);
    aggSpec.addChild(new AST(XQ.VariableRef, var.var));
    node.insertChild(node.getChildCount() - 2, aggSpec);
    return aggSpec;
  }

  private AST findAggSpec(AST node, Var var) {
    // find existing aggregate spec for re-use
    for (int i = 0; i < node.getChildCount() - 2; i++) {
      AST aggSpec = node.getChild(i);
      QNm aggVar = (QNm) aggSpec.getChild(0).getValue();
      if (aggVar.atomicCmp(var.var) == 0) {
        return aggSpec;
      }
    }
    return null;
  }

  /*
   * Inspect the references to the given non-grouping variable and introduce substitute bindings for
   * the appropriate aggregate.
   *
   * Example 1: The non-grouping variable $v is referred to by the expression fn:count($v). Here we
   * introduce a new substitute variable binding $count;v which is the computed count aggregate of
   * grouped $v's and replace the function expression with a variable reference to $count;v
   *
   * Example 2: The non-grouping variable $w is referenced in the expressions fn:avg($w) and
   * $w[position() > 3]. Here we create two substitute bindings $avg;w and $w for the aggregated
   * average of all $w values and the aggregated sequence of all $w's respectively.
   *
   * The names for the substitution variables are simple concatenations of the aggregate function name
   * and the variable name with a ";" in between. This are actually illegal QNm's but ensures that we
   * do not produce variable name collisions. If a particular aggregate binding already exists, e.g.,
   * from a previous optimizer rule, we simply reuse that variable to avoid that an aggregate is
   * computed twice.
   */
  private void introduceAggBindings(AST aggSpec, Var var, References refs) {
    QNm seqAggVar = null;
    QNm[] aggFunVars = new QNm[aggFuns.length];

    // collect all pre-existing aggregate bindings for re-use
    for (int i = 1; i < aggSpec.getChildCount(); i++) {
      AST binding = aggSpec.getChild(i);
      QNm name = (QNm) binding.getChild(0).getChild(0).getValue();
      int type = binding.getChild(1).getType();
      if (type == XQ.SequenceAgg) {
        seqAggVar = name;
      } else {
        int aggFunType = aggFunType(type);
        aggFunVars[aggFunType] = name;
      }
    }

    // inspect all references
    for (AST ref : refs.nodes()) {
      AST p = ref.getParent();
      boolean isAggFun = false;
      if (isCallWithOneArgument(p)) {
        QNm fun = (QNm) p.getValue();
        for (int i = 0; i < aggFuns.length; i++) {
          QNm aggFun = aggFuns[i];
          if (fun.atomicCmp(aggFun) == 0) {
            // create function aggregate binding if necessary
            if (aggFunVars[i] == null) {
              QNm subsitute = new QNm(Bits.BIT_NSURI, null, aggFun.getLocalName() + ";" + var.var.getLocalName());
              aggFunVars[i] = subsitute;
              AST agg = createBinding(subsitute, aggFunMap[i]);
              aggSpec.addChild(agg);
            }
            // replace whole function call with
            // sequence aggregate binding
            replaceRef(p, aggFunVars[i]);
            isAggFun = true;
            break;
          }
        }
      }
      if (!isAggFun) {
        // create sequence aggregate binding if necessary
        if (seqAggVar == null) {
          seqAggVar = var.var;
          AST agg = createBinding(var.var, XQ.SequenceAgg);
          aggSpec.addChild(agg);
        }
        // change variable ref directly to sequence aggregate binding
        replaceRef(ref, seqAggVar);
      }
    }
    if (refs.groupedAgain() && seqAggVar == null) {
      aggSpec.addChild(createBinding(var.var, XQ.SequenceAgg));
    }

    // delete pre-existing but unused bindings if possible
    // for (int i = 1; i < aggSpec.getChildCount(); i++) {
    // int type = aggSpec.getChild(i).getChild(1).getType();
    // if (type == XQ.SequenceAgg) {
    // if (!seqAggVarInUse) {
    // aggSpec.deleteChild(i);
    // }
    // } else {
    // int aggFunType = aggFunType(type);
    // if (!funVarInUse[aggFunType]) {
    // aggSpec.deleteChild(i);
    // }
    // }
    // }
  }

  private AST createBinding(QNm subsitute, int type) {
    AST agg = new AST(XQ.AggregateBinding);
    AST binding = new AST(XQ.TypedVariableBinding);
    binding.addChild(new AST(XQ.Variable, subsitute));
    agg.addChild(binding);
    agg.addChild(new AST(type));
    return agg;
  }

  public static void main(String[] args) throws QueryException {
    DefaultOptimizer.UNNEST = false;
    final class AggregateWalkOptimizer extends TopDownOptimizer {
      AggregateWalkOptimizer(Map<QNm, Str> options) {
        super(options);
        stages.add(stages.size() - 2, (sctx, ast) -> new GroupByAggregates().walk(ast));
      }
    }
    CompileChain cc = new CompileChain() {
      @Override
      protected Optimizer getOptimizer(Map<QNm, Str> options) {
        return new AggregateWalkOptimizer(options);
      }
    };
    Query xq = new Query(cc,
                         "let $x:= 1 "
                             + "let $y:= (for $a in (1 to 10) for $b in ($a to $a + 2) group by $b let $c := if ($x eq 1) then $b else () return <r b='{$c}' cnt='{count($a)}' vals='{$a}'/>) "
                             + "return $y");
    xq.prettyPrint();
    xq.serialize(new BrackitQueryContext(), System.out);
  }
}
