package io.brackit.query.compiler.optimizer.walker.topdown;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.Query;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.CompileChain;
import io.brackit.query.compiler.optimizer.Optimizer;
import io.brackit.query.compiler.optimizer.Stage;
import io.brackit.query.module.StaticContext;

/** The rules for joins sort variables by their scopes, so that any two scopes need an order: the one of opening. */
public class ScopeOrderTest {
  private static final class Scopes extends ScopeWalker {
    final List<Scope> opened = new ArrayList<>();

    Scopes(StaticContext sctx) {
      super(sctx);
    }

    @Override
    protected AST prepare(AST root) {
      AST prepared = super.prepare(root);
      for (AST node : getScopes()) {
        Scope scope = findScope(node);
        while (scope.parent != null) {
          scope = scope.parent;
        }
        opened.clear();
        add(scope);
      }
      return prepared;
    }

    @Override
    protected AST visit(AST node) {
      return node;
    }

    private void add(Scope scope) {
      opened.add(scope);
      for (Scope child = scope.firstChild; child != null; child = child.next) {
        add(child);
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = { "for $a in (1,2) for $b in (for $c in (1,2) let $d := $c return $d) return ($a,$b)",
      "let $x := (for $a in (1,2) return $a) let $y := (for $b in $x order by $b return $b) return ($x,$y)",
      "for $a in (1,2) for $b in (2,3) where $a = $b let $c := (some $d in (1,2) satisfies $d = $a) return $c" })
  public void scopesHaveTheOrderInWhichTheyAreOpened(String query) {
    List<Scopes> walkers = new ArrayList<>();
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
            AST plan = optimizer.optimize(sctx, ast);
            walkers.add(new Scopes(sctx));
            return walkers.getLast().walk(plan);
          }
        };
      }
    }, query);
    List<ScopeWalker.Scope> scopes = walkers.getLast().opened;
    assertTrue(scopes.size() > 4, scopes::toString);
    for (int i = 0; i < scopes.size(); i++) {
      for (int j = 0; j < scopes.size(); j++) {
        assertEquals(Integer.compare(i, j),
                     Integer.signum(scopes.get(i).compareTo(scopes.get(j))),
                     scopes.get(i) + " and " + scopes.get(j));
      }
    }
  }
}
