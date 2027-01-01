package io.brackit.query.update;

import java.util.List;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.update.json.op.DeleteArrayIndexOp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
}
