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
package io.brackit.query.update.json;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jsonitem.StoredObject;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.array.DRArray;
import io.brackit.query.update.UpdateList;
import io.brackit.query.update.json.op.InsertIntoArrayOp;
import io.brackit.query.update.json.op.ReplaceRecordValueOp;
import io.brackit.query.update.op.UpdateOp;

/** An object of a store is read and updated like an object in memory. */
public class StoredObjectTest {
  private static final QNm D = new QNm("d");

  private static final QNm E = new QNm("e");

  private static final String DATA = "[{\"a\": 1, \"b\": {\"c\": 2}}, {\"x\": [3, {\"y\": 4}], \"z\": null}, {}]";

  private static Sequence data(boolean stored) {
    Sequence data = new Query(DATA).evaluate(new BrackitQueryContext());
    return stored ? StoredObject.store(data) : data;
  }

  /** The output of the query, or the code of its error. */
  private static String run(String query, Sequence data) {
    QueryContext ctx = new BrackitQueryContext();
    ctx.bind(D, data);
    ctx.bind(E, StoredObject.store(data));
    StringWriter out = new StringWriter();
    try {
      new Query("declare variable $d external; declare variable $e external; " + query).serialize(ctx,
                                                                                                  new PrintWriter(out,
                                                                                                                  true));
      return out.toString();
    } catch (QueryException e) {
      return e.getCode().toString();
    }
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "insert json {'n': 5} into $d[0] | [{\"a\":1,\"b\":{\"c\":2},\"n\":5},{\"x\":[3,{\"y\":4}],\"z\":null},{}]",
      "insert json $d[0] into $d[2] | [{\"a\":1,\"b\":{\"c\":2}},{\"x\":[3,{\"y\":4}],\"z\":null},{\"a\":1,\"b\":{\"c\":2}}]",
      "insert json $d[0].b into $d[1].x[1] | [{\"a\":1,\"b\":{\"c\":2}},{\"x\":[3,{\"y\":4,\"c\":2}],\"z\":null},{}]",
      "delete json $d[0].a | [{\"b\":{\"c\":2}},{\"x\":[3,{\"y\":4}],\"z\":null},{}]",
      "delete json $d[0].b.c | [{\"a\":1,\"b\":{}},{\"x\":[3,{\"y\":4}],\"z\":null},{}]",
      "replace json value of $d[0].a with $d[2] | [{\"a\":{},\"b\":{\"c\":2}},{\"x\":[3,{\"y\":4}],\"z\":null},{}]",
      "rename json $d[0].a as 'n' | [{\"n\":1,\"b\":{\"c\":2}},{\"x\":[3,{\"y\":4}],\"z\":null},{}]",
      "(rename json $d[0].a as 'b', rename json $d[0].b as 'a') | [{\"b\":1,\"a\":{\"c\":2}},{\"x\":[3,{\"y\":4}],\"z\":null},{}]" })
  public void updatesOfAStoredObject(String update, String expected) {
    Sequence data = data(true);
    assertEquals("", run(update, data), update);
    assertEquals(expected, run("$d", data), update);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "insert json {'a': 5} into $d[0] | jerr:JNUP0006",
      "(insert json {'n': 5} into $d[0], insert json {'n': 6} into $d[0]) | jerr:JNUP0005",
      "rename json $d[0].a as 'b' | jerr:JNUP0006", "insert json $d[0] into $d[0] | jerr:JNUP0006" })
  public void aKeyIsNotGivenTwice(String update, String expected) {
    Sequence data = data(true);
    assertEquals(expected, run(update, data(false)), update);
    assertEquals(expected, run(update, data), update);
    assertEquals(run("$d", data(false)), run("$d", data), update);
  }

  /** Whether the objects are stored makes no difference to a query that reads them. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "{$d[0]}", "{$d[0], 'n': 1}", "{($d[0], $d[1])}", "{($d[0], {'n': 1})}",
      "{($d[0], $d[0])}", "$d[0]{a}", "$d[1]{\"z\", 0}", "$d[0].b.c", "$d[0]()", "$d[0]('a')", "keys($d)",
      "bit:fields($d[0])", "bit:values($d[0])", "bit:len($d[0])", "deep-equal($d[0], {'a': 1, 'b': {'c': 2}})",
      "for $f in bit:fields($d[0]) return $d[0].$f", "for $o in $d[] return {$o, 'n': 1}", "$d[0] instance of object()",
      "$d[1].x[[1]]", "$d..c", "copy $c := $d[0] modify insert json {'n': 1} into $c return $c" })
  public void queriesOfAStoredObject(String query) {
    assertEquals(run(query, data(false)), run(query, data(true)), query);
  }

  /** Stored objects are also the content, but not one that the same query changes: only the store knows such items. */
  @Test
  public void randomUpdates() {
    Random random = new Random(11);
    String[] paths = { "$d[0]", "$d[1]", "$d[2]", "$d[0].b", "$d[1].x[1]" };
    String[] keys = { "a", "b", "c", "x", "y", "z", "n" };
    for (int i = 0; i < 2000; i++) {
      List<String> updates = new ArrayList<>();
      for (int n = 1 + random.nextInt(3); n > 0; n--) {
        String target = paths[random.nextInt(paths.length)];
        String key = keys[random.nextInt(keys.length)];
        String content = random.nextBoolean()
            ? "{'" + key + "': " + n + "}"
            : paths[random.nextInt(paths.length)].replace("$d", "$e");
        updates.add(switch (random.nextInt(4)) {
          case 0 -> "insert json " + content + " into " + target;
          case 1 -> "delete json " + target + "." + key;
          case 2 -> "replace json value of " + target + "." + key + " with " + content;
          default -> "rename json " + target + "." + key + " as '" + keys[random.nextInt(keys.length)] + "'";
        });
      }
      String update = "(" + String.join(", ", updates) + ")";
      Sequence inMemory = data(false);
      Sequence stored = data(true);
      assertEquals(run(update, inMemory), run(update, stored), update);
      assertEquals(run("$d", inMemory), run("$d", stored), update);
    }
  }

  /** An object of a store cannot be in a value in memory, which is searched only if the query changes one of these. */
  @Test
  public void contentForAStoreIsNotSearched() {
    Object stored = (Object) StoredObject.store(new Query("{'a': 1}").evaluate(new BrackitQueryContext()));
    AtomicInteger searches = new AtomicInteger();
    DRArray content = new DRArray(new ArrayList<Sequence>(List.of(new Int32(1))) {
      @Override
      public Iterator<Sequence> iterator() {
        searches.incrementAndGet();
        return super.iterator();
      }
    }, 0, 1);
    apply(new ReplaceRecordValueOp(stored, new QNm("a"), content));
    assertEquals(0, searches.get());
    DArray array = new DArray(new ArrayList<>());
    apply(new ReplaceRecordValueOp(stored, new QNm("a"), content), new InsertIntoArrayOp(array, array, 0));
    assertEquals(1, searches.get());
    assertEquals("[[]]", run("$d", array));
  }

  private static void apply(UpdateOp... ops) {
    UpdateList updates = new UpdateList();
    for (UpdateOp op : ops) {
      updates.append(op);
    }
    updates.apply();
  }
}
