package io.brackit.query.compiler.optimizer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.Query;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.CompileChain;
import io.brackit.query.compiler.XQ;
import io.brackit.query.module.StaticContext;

/** Rules that keep the answer but are needed for the cost: joins instead of nested loops, aggregates without a list. */
public class OptimizedPlanTest {
  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      for $a in (1,2) for $b in (2,3) where $a = $b return $b | 1
      for $a in (1,2) for $b in (2,3) for $c in (3,4) where $a = $b and $b = $c return $b | 2
      for $a in (1,2) count $n for $b in (2,3) where $n = $b return $b | 1
      for $a in (1,2) order by $a for $b in (2,3) where $a = $b return $b | 1
      for $a in (1,2) let $k := $a mod 2 group by $k for $b in (2,3) where $k = $b return $b | 1
      for $a in (1,2) for $b in (2,3) count $n where $a = $b return $n | 0
      """)
  public void equalityOfTwoLoopsIsAJoin(String query, int joins) {
    assertEquals(joins, count(optimized(query), XQ.Join));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      for $a in (1,2) let $x := for $b in (2,3) where $b = $a return $b return fn:sum($x) | 1
      for $a in (1,2) let $x := for $b in (2,3) where $b = $a return $b return (fn:sum($x), $x) | 0
      for $a in (1,2) let $x := for $b in (2,3) where $b = $a return $b group by $a return fn:sum($x) | 1
      """)
  public void aSumOfANestedLoopNeedsNoList(String query, int sums) {
    assertEquals(sums, count(optimized(query), XQ.SumAgg));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      for $a in (1,2) return for $b in (2,3) where $b = $a return $b | 1
      for $a in (1,2) return for $b in (2,3) order by $b return $b | 2
      for $a in (1,2) return for $b in (2,3) group by $b return $b | 2
      for $a in (1,2) return for $b in (2,3) count $n return $n | 2
      """)
  public void aLoopAfterReturnBelongsToTheSamePipelineIfItSeesSingleRows(String query, int pipelines) {
    assertEquals(pipelines, count(optimized(query), XQ.PipeExpr));
  }

  /** The join of the nested loops also keeps the rows without a match; a second join would only do that. */
  @Test
  public void nestedLoopsOfALetNeedOneJoin() {
    AST plan = optimized(
                         "for $a in (1,2) let $x := for $b in (1,2) for $c in (2,3) where $b = $c return $c return [$x]");
    AST join = find(plan, XQ.Join);
    assertEquals(1, count(plan, XQ.Join));
    assertEquals(1, count(join.getChild(2), XQ.GroupBy));
  }

  private static AST find(AST node, int type) {
    for (int i = 0; i < node.getChildCount(); i++) {
      AST child = node.getChild(i);
      AST found = child.getType() == type ? child : find(child, type);
      if (found != null) {
        return found;
      }
    }
    return null;
  }

  private static AST optimized(String query) {
    AST[] plan = new AST[1];
    new Query(new CompileChain() {
      @Override
      protected Optimizer getOptimizer(Map<QNm, Str> options) {
        Optimizer optimizer = super.getOptimizer(options);
        return new Optimizer() {
          @Override
          public List<Stage> getStages() {
            return optimizer.getStages();
          }

          @Override
          public AST optimize(StaticContext sctx, AST ast) {
            return plan[0] = optimizer.optimize(sctx, ast);
          }
        };
      }
    }, query);
    return plan[0];
  }

  private static int count(AST node, int type) {
    int count = node.getType() == type ? 1 : 0;
    for (int i = 0; i < node.getChildCount(); i++) {
      count += count(node.getChild(i), type);
    }
    return count;
  }
}
