package io.brackit.query.update.json;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.JsonItem;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.object.ArrayObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The updating expressions of the JSONiq Extension to XQuery: what each one changes, and that an error leaves the
 * data as it was.
 */
public class JsonUpdateTest {
  private static final QNm D = new QNm("d");

  private static QueryContext bind(Sequence data) {
    QueryContext ctx = new BrackitQueryContext();
    ctx.bind(D, data);
    return ctx;
  }

  private static Sequence data(String json) {
    return new Query(json).evaluate(new BrackitQueryContext());
  }

  private static void run(String update, QueryContext ctx) {
    new Query("declare variable $d external; " + update).evaluate(ctx);
  }

  private static String print(Sequence data) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query("declare variable $d external; $d").serialize(bind(data), writer);
    writer.flush();
    return out.toString();
  }

  /** Runs the update on {@code $d} and returns {@code $d}. */
  private static String updated(String json, String update) {
    Sequence data = data(json);
    run(update, bind(data));
    return print(data);
  }

  /** The update raises the error and changes nothing. */
  private static void assertRefused(String code, String json, String update) {
    assertRefused(code, data(json), update);
  }

  private static void assertRefused(String code, Sequence data, String update) {
    String before = print(data);
    QueryException e = assertThrows(QueryException.class, () -> run(update, bind(data)), update);
    assertEquals(code, e.getCode().getLocalName(), update);
    assertEquals(before, print(data), update);
  }

  /** JNUP0008: the target is not a single object or array, whether by its type or because there is none. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      [{"n":{"a":1}},{"n":5}] | $d[1].n.a
      [{"n":5}]               | $d[0].n[0]
      [{"n":"s"}]             | $d[0].n.a
      [{"n":null}]            | $d[0].n.a
      [{"n":true}]            | $d[0].n.a
      [{"a":1},7]             | $d[].a
      [{"a":1}]               | $d[3].a
      [{"a":1}]               | $d[0].b.c
      [{"a":1}]               | ().a
      []                      | $d[].a
      """)
  public void aTargetThatIsNoObjectOrArrayIsRefused(String json, String target) {
    assertRefused("JNUP0008", json, "delete json " + target);
    assertRefused("JNUP0008", json, "replace json value of " + target + " with 5");
  }

  /** The stored numbers of a database are items of a JSON document as well as numbers. */
  @Test
  public void aStoredNumberIsNoTarget() {
    for (String update : new String[] { "delete json $d[0].n.a", "delete json $d[0].n[0]",
        "replace json value of $d[0].n.a with 5", "replace json value of $d[0].n[0] with 5" }) {
      Array data = new DArray(List.of(new ArrayObject(new QNm[] { new QNm("n") },
                                                      new Sequence[] { new StoredNumber(5) })));
      assertRefused("JNUP0008", data, update);
    }
  }

  private static final class StoredNumber extends Int32 implements JsonItem {
    StoredNumber(int value) {
      super(value);
    }
  }

  /** JNUP0016: the object has no such key. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      {"a":1}         | $d.b
      {"a":1}         | $d.(concat("","b"))
      {}              | $d.a
      [{"a":1},{}]    | $d[].a
      """)
  public void aMissingKeyIsRefused(String json, String target) {
    assertRefused("JNUP0016", json, "delete json " + target);
  }

  @Test
  public void replaceRefusesAMissingKey() {
    assertRefused("JNUP0016", "{\"a\":1}", "replace json value of $d.b with 5");
    assertRefused("JNUP0016", "[{}]", "replace json value of $d[].a with 5");
  }

  /** The specification allows one object or array as the target of a replacement. */
  @Test
  public void replaceRefusesSeveralTargets() {
    assertRefused("JNUP0008", "[{\"a\":1},{\"a\":2}]", "replace json value of $d[].a with 5");
  }

  /** JNUP0007: the selector is not a single position of an array or key of an object. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      [{"t":[1,2]},{"t":[1,2]}] | $d[1].t[]
      [1,2]                     | $d[()]
      [1,2]                     | $d["1"]
      [1,2]                     | $d[1.5]
      [1,2]                     | $d[(0,1)]
      [1,2]                     | $d.a
      {"a":1}                   | $d[0]
      {"a":1}                   | $d[]
      {"a":1}                   | $d.(())
      {"a":1}                   | $d.(0)
      """)
  public void aSelectorOfTheWrongKindIsRefused(String json, String target) {
    assertRefused("JNUP0007", json, "delete json " + target);
    assertRefused("JNUP0007", json, "replace json value of " + target + " with 5");
  }

  /** JNUP0016: the array has no such position. */
  @ParameterizedTest
  @ValueSource(strings = { "2", "-1", "4294967296", "18446744073709551616" })
  public void aPositionOutOfRangeIsRefused(String position) {
    assertRefused("JNUP0016", "[1,2]", "delete json $d[" + position + "]");
    assertRefused("JNUP0016", "[1,2]", "replace json value of $d[" + position + "] with 5");
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      [1,2,3]       | $d[1]                          | [1,3]
      [1,2,3]       | $d[xs:long(1)]                 | [1,3]
      [1,2,3]       | $d[xs:integer("2")]            | [1,2]
      {"a":1,"b":2} | $d.a                           | {"b":2}
      {"a":1,"b":2} | $d."a"                         | {"b":2}
      {"a":1,"b":2} | $d.(concat("","b"))            | {"a":1}
      {"1.5":1}     | $d.(1.5)                       | {}
      {"true":1}    | $d.(true())                    | {}
      {"a":(),"b":2} | $d.a                          | {"b":2}
      {"a":null}    | $d.a                           | {}
      [{"a":1},{"a":2}] | $d[].a                     | [{},{}]
      """)
  public void deleteRemovesWhatItsPathReads(String json, String target, String expected) {
    assertEquals(expected, updated(json, "delete json " + target));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      [1,2,3]       | $d[1]               | [1,5,3]
      [1,2,3]       | $d[xs:long(1)]      | [1,5,3]
      [1,2,3]       | $d[xs:integer("2")] | [1,2,5]
      [[1]]         | $d[][0]             | [[5]]
      {"a":1,"b":2} | $d.a                | {"a":5,"b":2}
      {"a":1,"b":2} | $d.(concat("","b")) | {"a":1,"b":5}
      {"1.5":1}     | $d.(1.5)            | {"1.5":5}
      {"a":()}      | $d.a                | {"a":5}
      [{"a":1}]     | $d[].a              | [{"a":5}]
      """)
  public void replaceChangesWhatItsPathReads(String json, String target, String expected) {
    assertEquals(expected, updated(json, "replace json value of " + target + " with 5"));
  }
}
