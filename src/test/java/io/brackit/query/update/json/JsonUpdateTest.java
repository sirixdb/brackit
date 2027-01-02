package io.brackit.query.update.json;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.JsonItem;
import io.brackit.query.jdm.json.UpdatableJsonItem;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.object.ArrayObject;
import io.brackit.query.sequence.ItemSequence;
import io.brackit.query.update.json.op.RenameRecordFieldOp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

  /** JSON insert, append and rename: the error for each wrong target, selector and content. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      JNUP0008 | {"n":5}       | insert json {"a":1} into $d.n
      JNUP0008 | {"n":5}       | insert json 1 into $d.n at position 0
      JNUP0008 | {"n":5}       | insert json 1 into $d.x
      JNUP0008 | [{},{}]       | insert json {"a":1} into $d[]
      JNUP0019 | {"a":1}       | insert json 5 into $d
      JNUP0019 | {"a":1}       | insert json ({"b":1},5) into $d
      JNUP0006 | {"a":1}       | insert json {"x":1,"a":2} into $d
      JNUP0006 | {"a":()}      | insert json {"a":2} into $d
      JNUP0016 | [1]           | insert json 5 into $d at position 2
      JNUP0016 | [1]           | insert json 5 into $d at position -1
      JNUP0016 | [1]           | insert json 5 into $d at position 4294967296
      JNUP0007 | [1]           | insert json 5 into $d at position "0"
      JNUP0007 | [1]           | insert json 5 into $d at position ()
      JNUP0008 | {"n":5}       | append json 1 into $d
      JNUP0008 | {"n":5}       | append json 1 into $d.n
      JNUP0008 | {"n":5}       | append json 1 into ()
      JNUP0008 | [[],[]]       | append json 1 into $d[]
      JNUP0008 | {"n":5}       | rename json $d.n.a as "b"
      JNUP0008 | {"n":5}       | rename json $d.x.a as "b"
      JNUP0008 | [{"a":1}]     | rename json $d.a as "b"
      JNUP0008 | [{"a":1}]     | rename json $d[0] as "b"
      JNUP0008 | {"a":1}       | rename json $d as "b"
      JNUP0016 | {"a":1}       | rename json $d.b as "c"
      JNUP0007 | {"a":1}       | rename json $d.(()) as "c"
      JNUP0007 | {"a":1}       | rename json $d.a as 5
      JNUP0007 | {"a":1}       | rename json $d.a as ()
      JNUP0007 | {"a":1}       | rename json $d.a as ("b","c")
      JNUP0006 | {"a":1,"b":2} | rename json $d.a as "b"
      """)
  public void insertAppendAndRenameRefuseAWrongTarget(String code, String json, String update) {
    assertRefused(code, json, update);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      {"a":1}       | insert json {"b":2,"c":3} into $d                     | {"a":1,"b":2,"c":3}
      [{"a":1}]     | insert json {"b":2} into $d[]                         | [{"a":1,"b":2}]
      {"a":1}       | insert json ({"b":2},{"c":3}) into $d                 | {"a":1,"b":2,"c":3}
      {"a":1}       | insert json (for $i in (2,3) return {concat("k",$i):$i}) into $d | {"a":1,"k2":2,"k3":3}
      {"a":1}       | insert json () into $d                                | {"a":1}
      [1,2]         | insert json 5 into $d at position 0                   | [5,1,2]
      [1,2]         | insert json 5 into $d at position 2                   | [1,2,5]
      [1,2]         | for $i in 1 return insert json 5 into $d at position $i | [1,5,2]
      [1,2]         | insert json 5 into $d                                 | [1,2,5]
      [1,2]         | append json 5 into $d                                 | [1,2,5]
      [[1]]         | append json 5 into $d[]                               | [[1,5]]
      {"a":1,"b":2} | rename json $d.a as "c"                               | {"c":1,"b":2}
      {"a":1}       | rename json $d.a as "a"                               | {"a":1}
      {"a":1}       | rename json $d.(concat("","a")) as concat("b","c")    | {"bc":1}
      {"a":1}       | rename json $d.a as 1.5                               | {"1.5":1}
      """)
  public void insertAppendAndRenameChangeTheirTarget(String json, String update, String expected) {
    assertEquals(expected, updated(json, update));
  }

  /** The positions of all updates of one query are those of the array before the first update. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      [1,2,3]     | (delete json $d[0], delete json $d[1])                                          | [3]
      [1,2]       | (delete json $d[0], delete json $d[1])                                          | []
      [1,2,3]     | (delete json $d[0], delete json $d[0])                                          | [2,3]
      [1,2,3]     | (delete json $d[2], delete json $d[0], delete json $d[2])                       | [2]
      [1,2,3,4]   | for $i in (0,1,3) return delete json $d[$i]                                     | [3]
      [1,2,3]     | (insert json 9 into $d at position 0, delete json $d[0])                        | [9,2,3]
      [1,2,3]     | (insert json 9 into $d at position 0, replace json value of $d[0] with 7)       | [9,7,2,3]
      [1,2,3]     | (insert json 9 into $d at position 1, insert json 8 into $d at position 2)      | [1,9,2,8,3]
      [1,2,3]     | (insert json 9 into $d at position 3, delete json $d[2], append json 8 into $d) | [1,2,9,8]
      [1,2,3]     | (replace json value of $d[1] with 7, delete json $d[1], delete json $d[0])      | [3]
      [[1,2],[3]] | (delete json $d[0][0], delete json $d[0], delete json $d[1][0])                 | [[]]
      [[1,2],[3]] | (delete json $d[0][0], delete json $d[1][0], delete json $d[0][1])              | [[],[]]
      """)
  public void positionsReferToTheArrayBeforeTheUpdates(String json, String updates, String expected) {
    assertEquals(expected, updated(json, updates));
  }

  /**
   * JSONiq, application of updates: every update names the fields of the object as it was before the first one, the
   * order of the updates does not matter, and two fields of the same name are an error only after all of them have
   * been applied. A key that one update takes away is therefore free for another one.
   */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`',
      textBlock = """
          {"a":1,"b":2}       | delete json $d.a; insert json {"a":3} into $d                         | {"b":2,"a":3}
          {"a":1,"b":2}       | delete json $d.a; delete json $d.a; insert json {"a":3} into $d       | {"b":2,"a":3}
          {"a":1,"b":2}       | delete json $d.a; insert json {"c":4,"a":3} into $d                   | {"b":2,"c":4,"a":3}
          {"a":1,"b":2}       | delete json $d.a; replace json value of $d.a with 9; insert json {"a":3} into $d | {"b":2,"a":3}
          {"a":1,"b":2}       | rename json $d.a as "c"; insert json {"a":3} into $d                  | {"c":1,"b":2,"a":3}
          {"a":1,"b":2}       | rename json $d.a as "b"; delete json $d.b                             | {"b":1}
          {"a":1,"b":2}       | rename json $d.a as "b"; replace json value of $d.b with 9; delete json $d.b | {"b":1}
          {"a":1,"b":2}       | rename json $d.a as "b"; rename json $d.b as "c"                      | {"b":1,"c":2}
          {"a":1,"b":2}       | rename json $d.a as "b"; rename json $d.b as "a"                      | {"b":1,"a":2}
          {"a":1,"b":2}       | rename json $d.a as "b"; rename json $d.b as "a"; replace json value of $d.a with 9 | {"b":9,"a":2}
          {"a":1,"b":2,"c":3} | rename json $d.a as "b"; rename json $d.b as "c"; rename json $d.c as "d" | {"b":1,"c":2,"d":3}
          {"a":1,"b":2,"c":3} | rename json $d.a as "b"; rename json $d.b as "c"; rename json $d.c as "a" | {"b":1,"c":2,"a":3}
          {"a":1,"b":2,"a'":3,"c":4} | rename json $d.a as "b"; rename json $d.b as "a"; rename json $d.c as "a''" | {"b":1,"a":2,"a'":3,"a''":4}
          {"a":1,"b":2}       | rename json $d.a as "b"; delete json $d.a                             | {"b":2}
          {"a":1,"b":2}       | rename json $d.a as "b"; delete json $d.a; insert json {"a":3} into $d | {"b":2,"a":3}
          {"a":1,"b":2}       | rename json $d.a as "a"; insert json {"c":3} into $d                  | {"a":1,"b":2,"c":3}
          {"a":{"x":1}}       | delete json $d.a; insert json {"y":2} into $d.a; insert json {"a":3} into $d | {"a":3}
          [{"a":1},{"a":2}]   | delete json $d[].a; for $o in $d[] return insert json {"a":3} into $o; append json 5 into $d | [{"a":3},{"a":3},5]
          """)
  public void aKeyThatIsTakenAwayIsFreeInTheSameQuery(String json, String updates, String expected) {
    List<String> order = new ArrayList<>(List.of(updates.split(";")));
    for (int i = 0; i < order.size(); i++) {
      assertEquals(expected, updated(json, "(" + String.join(", ", order) + ")"), order.toString());
      assertEquals(expected,
                   updated(json, "(" + String.join(", ", order.reversed()) + ")"),
                   order.reversed().toString());
      Collections.rotate(order, 1);
    }
  }

  /** JNUP0006 if an object would have two fields of the same name after all updates. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      {"a":1}             | insert json {"y":1} into $d, rename json $d.a as "y"
      {"a":1,"b":2}       | insert json {"a":3} into $d, delete json $d.b
      {"a":1,"b":2}       | insert json {"a":3} into $d, replace json value of $d.a with 3
      {"a":1,"b":2}       | insert json {"b":3} into $d, rename json $d.a as "b", delete json $d.b
      {"a":1,"b":2}       | insert json {"b":3} into $d, rename json $d.a as "b", delete json $d.a
      {"a":1,"b":2}       | rename json $d.a as "c", rename json $d.b as "c"
      {"a":1,"b":2}       | rename json $d.a as "b", rename json $d.b as "b"
      {"a":1,"b":2}       | rename json $d.a as "a", insert json {"a":3} into $d
      [{"a":1},{"a":1}]   | delete json $d[0].a, insert json {"a":3} into $d[1]
      """)
  public void twoFieldsOfOneNameAfterAllUpdatesAreRefused(String json, String updates) {
    assertRefused("JNUP0006", json, "(" + updates + ")");
  }

  /** Any set of updates of one object, in any order, against the rule for the object after all of them. */
  @Test
  public void updatesOfOneObjectAgreeWithTheModel() {
    Random random = new Random(20270102);
    String[] keys = { "a", "b", "c", "d", "e" };
    int refused = 0;
    for (int run = 0; run < 2000; run++) {
      Map<String, String> before = new LinkedHashMap<>();
      for (String key : keys) {
        if (random.nextInt(3) > 0) {
          before.put(key, key + key);
        }
      }
      Map<String, String> values = new HashMap<>(before);
      Map<String, String> names = new HashMap<>();
      Set<String> deleted = new HashSet<>();
      Map<String, String> inserted = new LinkedHashMap<>();
      List<String> updates = new ArrayList<>();
      for (String key : before.keySet()) {
        if (random.nextInt(4) == 0) {
          deleted.add(key);
          updates.add("delete json $d." + key);
        }
        if (random.nextInt(4) == 0) {
          values.put(key, "new " + key);
          updates.add("replace json value of $d.%s with \"new %s\"".formatted(key, key));
        }
        if (random.nextInt(2) == 0) {
          names.put(key, keys[random.nextInt(keys.length)]);
          updates.add("rename json $d.%s as \"%s\"".formatted(key, names.get(key)));
        }
      }
      for (String key : keys) {
        if (random.nextInt(4) == 0) {
          inserted.put(key, "inserted " + key);
          updates.add("insert json {\"%s\":\"inserted %s\"} into $d".formatted(key, key));
        }
      }
      Collections.shuffle(updates, random);

      Map<String, String> expected = new TreeMap<>(inserted);
      int fields = inserted.size();
      for (String key : before.keySet()) {
        if (!deleted.contains(key)) {
          expected.put(names.getOrDefault(key, key), values.get(key));
          fields++;
        }
      }
      updates.add("()");
      String update = "(" + String.join(", ", updates) + ")";
      if (fields > expected.size()) {
        assertRefused("JNUP0006", json(before), update);
        refused++;
      } else {
        assertEquals(expected, fields(updated(json(before), update)), json(before) + " " + update);
      }
    }
    assertTrue(refused > 200 && refused < 1800, "refused: " + refused);
  }

  private static String json(Map<String, String> fields) {
    StringJoiner json = new StringJoiner(",", "{", "}");
    fields.forEach((key, value) -> json.add("\"" + key + "\":\"" + value + "\""));
    return json.toString();
  }

  private static Map<String, String> fields(String json) {
    Map<String, String> fields = new TreeMap<>();
    for (String field : json.substring(1, json.length() - 1).split(",")) {
      if (!field.isEmpty()) {
        String[] parts = field.replace("\"", "").split(":");
        assertNull(fields.put(parts[0], parts[1]), json);
      }
    }
    return fields;
  }

  /**
   * JSONiq, merging of updates: two updates of one kind may not have the same target and selector; JNUP0009 for two
   * replacements, JNUP0010 for two renamings and JNUP0005 for two insertions. Neither of the two values may be dropped
   * without a word.
   */
  @ParameterizedTest
  @CsvSource(delimiter = '|',
      textBlock = """
              JNUP0009 | {"a":1,"b":2} | replace json value of $d.a with 5, replace json value of $d.a with 6
              JNUP0009 | {"a":1,"b":2} | replace json value of $d.a with 5, replace json value of $d.a with 5
              JNUP0009 | {"a":1,"b":2} | for $i in (5,6) return replace json value of $d.a with $i
              JNUP0009 | {"a":1,"b":2} | replace json value of $d.b with 3, replace json value of $d.a with 5, replace json value of $d.("a") with 6
              JNUP0009 | {"a":1,"b":2} | replace json value of $d.a with 5, delete json $d.a, replace json value of $d.a with 6
              JNUP0009 | [1,2]         | replace json value of $d[1] with 5, replace json value of $d[1] with 6
              JNUP0009 | [[1],[1]]     | replace json value of $d[0][0] with 5, replace json value of $d[1][0] with 5, replace json value of $d[1][0] with 6
              JNUP0010 | {"a":1,"b":2} | rename json $d.a as "c", rename json $d.a as "d"
          JNUP0010 | {"a":1,"b":2} | rename json $d.a as "c", rename json $d.b as "d", rename json $d.a as "c"
          JNUP0005 | {"a":1}       | insert json {"x":1,"y":1} into $d, insert json {"z":1,"y":2} into $d
              JNUP0005 | {"a":1}       | insert json ({"y":1},{"y":1}) into $d
              """)
  public void twoUpdatesOfOneTargetAreRefused(String code, String json, String updates) {
    assertRefused(code, json, "(" + updates + ")");
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      {"a":1,"b":1} | replace json value of $d.a with 5, replace json value of $d.b with 6       | {"a":5,"b":6}
      [1,1]         | replace json value of $d[0] with 5, replace json value of $d[1] with 6     | [5,6]
      [[1],[1]]     | replace json value of $d[0][0] with 5, replace json value of $d[1][0] with 6 | [[5],[6]]
      [{"a":1},{"a":1}] | for $o in $d[] return replace json value of $o.a with 5                | [{"a":5},{"a":5}]
      {"a":1,"b":2} | rename json $d.a as "c", rename json $d.b as "d"                           | {"c":1,"d":2}
      {"a":1,"b":2} | rename json $d.a as "c", replace json value of $d.a with 5                 | {"c":5,"b":2}
      {"a":1,"b":2} | rename json $d.a as "c", delete json $d.a                                  | {"b":2}
      {"a":1,"b":2} | rename json $d.a as "c", delete json $d.b                                  | {"c":1}
      [{"a":1},{"a":1}] | for $o in $d[] return rename json $o.a as "b"                          | [{"b":1},{"b":1}]
      [{},{}]       | for $o in $d[] return insert json {"a":5} into $o                          | [{"a":5},{"a":5}]
      """)
  public void updatesOfDifferentTargetsAreAllApplied(String json, String updates, String expected) {
    assertEquals(expected, updated(json, "(" + updates + ")"));
  }

  /**
   * JSONiq, jupd:insert-into-array: each item of the content becomes a member of the array, in the order of the
   * sequence. Insertions at the same position are merged in the order of the query.
   */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`',
      textBlock = """
          [1,2]     | append json (3,4) into $d                                           | [1,2,3,4]
          [1,2]     | append json (3,"b",null,[4,5],{"c":6}) into $d                      | [1,2,3,"b",null,[4,5],{"c":6}]
          [1,2]     | append json () into $d                                              | [1,2]
          [1,2]     | append json null into $d                                            | [1,2,null]
          [1,2]     | append json [3,4] into $d                                           | [1,2,[3,4]]
          [1,2]     | append json (for $i in 3 to 5 return $i * 2) into $d                | [1,2,6,8,10]
          [1,2]     | append json $d[] into $d                                            | [1,2,1,2]
          [1,2]     | (append json (3,4) into $d, append json (5,6) into $d)              | [1,2,3,4,5,6]
          [1,2]     | insert json (3,4) into $d                                           | [1,2,3,4]
          [1,2]     | insert json () into $d                                              | [1,2]
          [1,2]     | insert json (3,4) into $d at position 0                             | [3,4,1,2]
          [1,2]     | insert json (3,4,5) into $d at position 1                           | [1,3,4,5,2]
          [1,2]     | insert json (3,4) into $d at position 2                             | [1,2,3,4]
          [1,2]     | insert json () into $d at position 1                                | [1,2]
          [1,2]     | insert json $d[] into $d at position 1                              | [1,1,2,2]
          []        | insert json (3,4) into $d at position 0                             | [3,4]
          [1,2]     | (insert json (3,4) into $d at position 1, insert json (5,6) into $d at position 1)     | [1,3,4,5,6,2]
          [1,2]     | (insert json (3,4) into $d at position 1, delete json $d[1], insert json 5 into $d at position 0) | [5,1,3,4]
          [1,2]     | (insert json (3,4) into $d at position 1, replace json value of $d[1] with (7,8))      | [1,3,4,[7,8]]
          [1,2]     | (insert json (3,4) into $d at position 2, append json (5,6) into $d)                   | [1,2,3,4,5,6]
          """)
  public void everyItemOfTheContentBecomesAMember(String json, String update, String expected) {
    assertEquals(expected, updated(json, update));
  }

  @Test
  public void emptyContentStillNeedsATarget() {
    assertRefused("JNUP0008", "{\"n\":5}", "append json () into $d.n");
    assertRefused("JNUP0016", "[1]", "insert json () into $d at position 2");
  }

  /** Any set of updates of one array against a model that marks the entries of the original array. */
  @Test
  public void updatesOfOneArrayAgreeWithTheModel() {
    Random random = new Random(20270103);
    for (int run = 0; run < 300; run++) {
      int length = 1 + random.nextInt(6);
      List<String> entries = new ArrayList<>();
      List<List<String>> before = new ArrayList<>();
      for (int i = 0; i <= length; i++) {
        entries.add(i < length ? String.valueOf(i) : null);
        before.add(new ArrayList<>());
      }
      String json = entries.subList(0, length).toString();
      Set<Integer> replaced = new HashSet<>();
      Set<Integer> deleted = new HashSet<>();
      List<String> updates = new ArrayList<>();
      for (int i = 0, count = 1 + random.nextInt(6); i < count; i++) {
        String value = String.valueOf(100 + i);
        int position = random.nextInt(length);
        switch (random.nextInt(3)) {
          case 0 -> {
            deleted.add(position);
            updates.add("delete json $d[" + position + "]");
          }
          case 1 -> {
            if (replaced.add(position)) {
              entries.set(position, value);
              updates.add("replace json value of $d[" + position + "] with " + value);
            }
          }
          default -> {
            position = random.nextInt(length + 1);
            List<String> values = new ArrayList<>();
            for (int j = 0, items = random.nextInt(4); j < items; j++) {
              values.add(value + j);
            }
            before.get(position).addAll(values);
            updates.add("insert json (" + String.join(",", values) + ") into $d at position " + position);
          }
        }
      }
      StringJoiner expected = new StringJoiner(",", "[", "]");
      for (int i = 0; i <= length; i++) {
        before.get(i).forEach(expected::add);
        if (i < length && !deleted.contains(i)) {
          expected.add(entries.get(i));
        }
      }
      String actual = updated(json, "(" + String.join(", ", updates) + ", ())");
      assertEquals(expected.toString(), actual, json + " " + updates);
    }
  }

  /** An item of a store that can be replaced and deleted itself, without a path to it. */
  private static final class StoredItem extends Int32 implements UpdatableJsonItem {
    private final List<Object> calls = new ArrayList<>();

    private StoredItem(int value) {
      super(value);
    }

    @Override
    public void replaceValue(Sequence newValue) {
      calls.add(newValue);
    }

    @Override
    public void delete() {
      calls.add("deleted");
    }
  }

  @Test
  public void aStoredItemIsATargetWithoutAPath() {
    StoredItem first = new StoredItem(1);
    StoredItem second = new StoredItem(2);
    run("delete json $d", bind(new ItemSequence(first, second)));
    assertEquals(List.of("deleted"), first.calls);
    assertEquals(List.of("deleted"), second.calls);

    StoredItem third = new StoredItem(3);
    run("replace json value of $d with 5", bind(third));
    assertEquals(List.of(new Int32(5)), third.calls);
    run("replace json value of $d with 6", bind(new ItemSequence(third)));
    assertEquals(List.of(new Int32(5), new Int32(6)), third.calls);
  }

  /** Two items of a store are different targets even if they have the same value. */
  @Test
  public void storedItemsOfTheSameValueAreDifferentTargets() {
    String both = "declare variable $e external; (%s, %s)";
    StoredItem first = new StoredItem(1);
    StoredItem second = new StoredItem(1);
    QueryContext ctx = bind(first);
    ctx.bind(new QNm("e"), second);
    run(both.formatted("replace json value of $d with 5", "replace json value of $e with 6"), ctx);
    assertEquals(List.of(new Int32(5)), first.calls);
    assertEquals(List.of(new Int32(6)), second.calls);

    run(both.formatted("delete json $d", "replace json value of $e with 7"), ctx);
    assertEquals(List.of(new Int32(5), "deleted"), first.calls);
    assertEquals(List.of(new Int32(6), new Int32(7)), second.calls);

    run("(delete json $d, replace json value of $d with 8)", ctx);
    assertEquals(List.of(new Int32(5), "deleted", "deleted"), first.calls);

    QueryException e = assertThrows(QueryException.class,
                                    () -> run("(replace json value of $d with 8, replace json value of $d with 9)",
                                              ctx));
    assertEquals("JNUP0009", e.getCode().getLocalName());
    assertEquals(3, first.calls.size());
  }

  /** A store may hand out a new object for the same array or object on each access; they are equal. */
  @Test
  public void equalObjectsAndArraysOfAStoreAreOneTarget() {
    for (String target : new String[] { "{\"a\":1}", "[1]" }) {
      String selector = target.startsWith("{") ? ".a" : "[0]";
      Sequence data = data(target);
      QueryContext ctx = bind(StoredView.of(data));
      ctx.bind(new QNm("e"), StoredView.of(data));
      String update = "declare variable $e external; (replace json value of $d%1$s with 5, %2$s $e%1$s %3$s)";
      QueryException e = assertThrows(QueryException.class,
                                      () -> run(update.formatted(selector, "replace json value of", "with 6"), ctx));
      assertEquals("JNUP0009", e.getCode().getLocalName(), target);
      run(update.formatted(selector, "delete json", ""), ctx);
      assertEquals(target.startsWith("{") ? "{}" : "[]", print(data));
    }
  }

  /** The codes of XQuery Update 1.0 §2.4.2 and §2.4.3 for a target without a path. */
  @Test
  public void targetsWithoutAPathFollowXQueryUpdate() {
    StoredItem item = new StoredItem(1);
    assertRefused("XUTY0007", new Int32(1), "delete json $d");
    assertRefused("XUTY0008", new Int32(1), "replace json value of $d with 5");
    assertRefused("XUTY0008", new ItemSequence(item, item), "replace json value of $d with 5");
    assertRefused("XUDY0027", new ItemSequence(), "replace json value of $d with 5");
    run("delete json $d", bind(new ItemSequence()));
    assertEquals(List.of(), item.calls);
  }

  /** The data of a store as it is seen through one access: another object each time, equal by the node. */
  private record StoredView(Sequence data) implements InvocationHandler {
    static Sequence of(Sequence data) {
      Class<?> type = data instanceof Array ? Array.class : io.brackit.query.jdm.json.Object.class;
      return (Sequence) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, new StoredView(data));
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] arguments) throws Throwable {
      if (method.getName().equals("hashCode")) {
        return System.identityHashCode(data);
      }
      if (method.getName().equals("equals")) {
        return Proxy.isProxyClass(arguments[0].getClass()) && Proxy.getInvocationHandler(
                                                                                         arguments[0]) instanceof StoredView other
            && data == other.data;
      }
      return method.invoke(data, arguments);
    }
  }

  /**
   * The name that a cycle of renamings uses in between is not one that the object has: that field can still be read.
   */
  @Test
  public void aCycleOfRenamingsLeavesTheOtherFieldsAlone() {
    QueryContext ctx = bind(data("{\"a\":1,\"b\":2,\"a'\":3}"));
    run("rename json $d.a as \"b\", rename json $d.b as \"a\"", ctx);
    assertEquals("312",
                 new Query("declare variable $d external; concat($d.\"a'\", $d.b, $d.a)").evaluate(ctx).toString());
  }

  @Test
  public void aRenamingNamesItsFieldAndTheNewName() {
    String text = new RenameRecordFieldOp((io.brackit.query.jdm.json.Object) data("{\"a\":1}"),
                                          new QNm("a"),
                                          new QNm("b")).toString();
    assertTrue(text.endsWith(" field a to b"), text);
  }

  /** A store hands out a new instance for the same array on each access; the two updates have one target. */
  @Test
  public void twoInstancesOfAStoredArrayAreOneTarget() {
    UpdatableJsonItem first = storedArray("7");
    for (String operation : new String[] { "replace json value of $d with 5, replace json value of $e with 6",
        "replace json value of $d with 5, replace json value of $d with 6" }) {
      QueryContext ctx = bind(first);
      ctx.bind(new QNm("e"), storedArray("7"));
      QueryException e = assertThrows(QueryException.class,
                                      () -> run("declare variable $e external; (" + operation + ")", ctx));
      assertEquals("JNUP0009", e.getCode().getLocalName());
    }
    QueryContext ctx = bind(first);
    ctx.bind(new QNm("e"), storedArray("8"));
    run("declare variable $e external; (replace json value of $d with 5, replace json value of $e with 6)", ctx);
  }

  /** An array of a store that can be replaced by itself. Two are equal if they stand for the same node. */
  private static UpdatableJsonItem storedArray(String node) {
    InvocationHandler handler = (proxy, method, arguments) -> switch (method.getName()) {
      case "equals" -> Proxy.isProxyClass(arguments[0].getClass()) && proxy.toString().equals(arguments[0].toString());
      case "hashCode" -> node.hashCode();
      case "toString" -> node;
      case "replaceValue" -> null;
      default -> method.invoke(data("[1]"), arguments);
    };
    return (UpdatableJsonItem) Proxy.newProxyInstance(UpdatableJsonItem.class.getClassLoader(),
                                                      new Class<?>[] { UpdatableJsonItem.class, Array.class },
                                                      handler);
  }
}
