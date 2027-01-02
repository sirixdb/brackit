package io.brackit.query.update;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.ErrorCode;
import io.brackit.query.expr.TryCatchExpr;
import io.brackit.query.expr.SequenceExpr;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.Tuple;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.module.MainModule;
import io.brackit.query.sequence.BaseIter;
import io.brackit.query.sequence.LazySequence;
import io.brackit.query.update.json.op.DeleteArrayIndexOp;
import io.brackit.query.update.json.op.InsertIntoArrayOp;
import io.brackit.query.util.ExprUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * XQuery Update Facility 1.0 §2.4 and §3.2.2: a query is a snapshot. Its updates are applied once, at its end, and
 * none of them if it fails.
 */
public class QuerySnapshotTest {
  private Array data;

  private QueryContext ctx;

  @BeforeEach
  public void setUp() {
    data = new DArray(List.of(new Int32(1), new Int32(2), new Int32(3)));
    ctx = new BrackitQueryContext();
    ctx.bind(new QNm("d"), data);
  }

  private void run(String query) {
    new Query("declare variable $d external; " + query).evaluate(ctx);
  }

  private void assertEntries(Integer... expected) {
    assertEquals(List.of(expected), data.values().stream().map(value -> ((Int32) value).intValue()).toList());
  }

  @Test
  public void updatesAreAppliedOnce() {
    run("delete json $d[0]");
    assertEntries(2, 3);
    run("1 + 1");
    assertEntries(2, 3);
    run("delete json $d[0]");
    assertEntries(3);
  }

  @Test
  public void updatesOfAFailedQueryAreDropped() {
    assertThrows(QueryException.class, () -> run("(delete json $d[0], delete json $d[7])"));
    assertThrows(QueryException.class, () -> run("for $i in (0, 7) return delete json $d[$i]"));
    run("1 + 1");
    assertEntries(1, 2, 3);
    run("delete json $d[2]");
    assertEntries(1, 2);
  }

  @ParameterizedTest
  @CsvSource({ "0, 1 2 3", "1, 2 3", "2, 1 2", "3, 1", "4, 1 2 3", "5, 1 2" })
  public void onlySelectedBranchesContributeUpdates(int scenario, String expected) {
    Expr deleteFirst = expression("delete json $d[0]");
    Expr deleteSecond = expression("delete json $d[1]");
    Expr deleteLast = expression("delete json $d[2]");
    Expr error = expression("error()");
    Expr empty = expression("()");
    Expr failed = new SequenceExpr(new Expr[] { deleteFirst, error });
    Expr caught = catching(failed, empty);
    Expr body = switch (scenario) {
      case 0 -> caught;
      case 1 -> catching(deleteFirst, deleteSecond);
      case 2 -> new SequenceExpr(new Expr[] { deleteLast, caught });
      case 3 -> new SequenceExpr(new Expr[] { deleteLast, catching(failed, deleteSecond) });
      case 4 -> catching(new SequenceExpr(new Expr[] { deleteLast, catching(failed,
                                                                            new SequenceExpr(new Expr[] { deleteSecond,
                                                                                error })) }), empty);
      case 5 -> catching(catching(failed,
                                  deleteSecond,
                                  new TryCatchExpr.Name("FOAR0001", "http://www.w3.org/2005/xqt-errors")), deleteLast);
      default -> throw new IllegalArgumentException();
    };
    MainModule module = new MainModule();
    module.setExpr(body);
    new Query(module).evaluate(ctx);
    assertEquals(expected,
                 data.values()
                     .stream()
                     .map(java.lang.Object::toString)
                     .collect(java.util.stream.Collectors.joining(" ")));
    run("()");
    assertEquals(expected,
                 data.values()
                     .stream()
                     .map(java.lang.Object::toString)
                     .collect(java.util.stream.Collectors.joining(" ")));
  }

  private static Expr expression(String query) {
    return new Query("declare variable $d external; " + query).getModule().getBody();
  }

  private static TryCatchExpr catching(Expr body, Expr handler, TryCatchExpr.ErrorCatch... names) {
    return new TryCatchExpr(body,
                            new TryCatchExpr.ErrorCatch[][] { names.length == 0
                                ? new TryCatchExpr.ErrorCatch[] { new TryCatchExpr.Wildcard() }
                                : names },
                            new Expr[] { handler },
                            false,
                            false,
                            false,
                            false,
                            false,
                            false);
  }

  @ParameterizedTest
  @CsvSource({ "false, false", "false, true", "true, false", "true, true" })
  public void failedExtensionBranchesDiscardOnlyTheirUpdates(boolean lazy, boolean overflow) {
    ctx.addPendingUpdate(new DeleteArrayIndexOp(data, 2));
    Expr body = new Expr() {
      private Sequence fail(QueryContext context) {
        context.addPendingUpdate(new DeleteArrayIndexOp(data, 0));
        if (overflow) {
          throw new StackOverflowError();
        }
        throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
      }

      @Override
      public Sequence evaluate(QueryContext context, Tuple tuple) {
        if (!lazy) {
          return fail(context);
        }
        return new LazySequence() {
          @Override
          public Iter iterate() {
            return new BaseIter() {
              @Override
              public Item next() {
                fail(context);
                return null;
              }

              @Override
              public void close() {
              }
            };
          }
        };
      }

      @Override
      public Item evaluateToItem(QueryContext context, Tuple tuple) {
        return ExprUtil.asItem(evaluate(context, tuple));
      }

      @Override
      public boolean isUpdating() {
        return true;
      }

      @Override
      public boolean isVacuous() {
        return true;
      }
    };
    MainModule module = new MainModule();
    module.setExpr(catching(body, expression("()")));
    new Query(module).evaluate(ctx);
    assertEntries(1, 2);
    run("()");
    assertEntries(1, 2);
  }

  @Test
  public void updatesThatFailToApplyAreNotAppliedAgain() {
    ctx.addPendingUpdate(new DeleteArrayIndexOp(data, 7));
    assertThrows(QueryException.class, () -> run("()"));
    run("delete json $d[0]");
    assertEntries(2, 3);
  }

  /** The caller of a query may have added updates of its own. */
  @Test
  public void updatesFromBeforeAFailedQueryRemainPending() {
    ctx.addPendingUpdate(new DeleteArrayIndexOp(data, 0));
    assertThrows(QueryException.class, () -> run("(delete json $d[1], delete json $d[7])"));
    assertEntries(1, 2, 3);
    run("()");
    assertEntries(2, 3);
  }

  @Test
  public void xmlUpdatesAreAppliedOnce() {
    QueryContext xml = new BrackitQueryContext();
    xml.bind(new QNm("x"), new Query("<r/>").evaluate(new BrackitQueryContext()));
    String declaration = "declare variable $x external; ";
    new Query(declaration + "insert node <a/> into $x").evaluate(xml);
    new Query(declaration + "1").evaluate(xml);
    assertNotNull(new Query(declaration + "$x/a").evaluate(xml));
    assertEquals("1", new Query(declaration + "count($x/a)").evaluate(xml).toString());
  }

  /** The result of a query with updates is not evaluated again: this would add all updates once more. */
  @Test
  public void readingTheResultUpdatesNothing() {
    for (String update : List.of("for $i in (4, 5) return append json $i into $d",
                                 "for $i in (0, 1) return delete json $d[$i]",
                                 "for $i in (1, 0) return replace json value of $d[$i] with $d[$i] + 1",
                                 "declare updating function local:f($a) { for $i in (4, 5) return append json $i into $a }; local:f($d)")) {
      setUp();
      run(update);
      List<Sequence> expected = List.copyOf(data.values());

      setUp();
      StringWriter out = new StringWriter();
      Query query = new Query("declare variable $d external; " + update);
      query.serialize(ctx, new PrintWriter(out));
      assertEquals("", out.toString(), update);
      run("()");
      assertEquals(expected, data.values(), update);

      setUp();
      Sequence result = query.execute(ctx);
      for (int i = 0; i < 2 && result != null; i++) {
        try (Iter items = result.iterate()) {
          assertNull(items.next(), update);
        }
      }
      run("()");
      assertEquals(expected, data.values(), update);
    }
  }

  /** An updating expression of an extension may return items, too. */
  @Test
  public void itemsOfAnUpdatingExpressionAreKept() {
    MainModule module = new MainModule();
    module.setExpr(new AppendAndReturn());
    Sequence result = new Query(module).execute(ctx);
    assertEntries(1, 2, 3, 7, 8);
    for (int i = 0; i < 2; i++) {
      List<Item> items = new ArrayList<>();
      try (Iter iter = result.iterate()) {
        for (Item item; (item = iter.next()) != null;) {
          items.add(item);
        }
      }
      assertEquals(List.of(new Int32(7), new Int32(8)), items);
    }
    run("()");
    assertEntries(1, 2, 3, 7, 8);
  }

  private final class AppendAndReturn implements Expr {
    @Override
    public Sequence evaluate(QueryContext ctx, Tuple tuple) {
      return new LazySequence() {
        @Override
        public Iter iterate() {
          return new BaseIter() {
            private int next = 7;

            @Override
            public Item next() {
              if (next > 8) {
                return null;
              }
              Item item = new Int32(next++);
              ctx.addPendingUpdate(new InsertIntoArrayOp(data, item, 3));
              return item;
            }

            @Override
            public void close() {
            }
          };
        }
      };
    }

    @Override
    public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
      return ExprUtil.asItem(evaluate(ctx, tuple));
    }

    @Override
    public boolean isUpdating() {
      return true;
    }

    @Override
    public boolean isVacuous() {
      return false;
    }
  }
}
