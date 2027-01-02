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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.QNm;
import io.brackit.query.function.json.FastJSONParser;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.array.DRArray;

/** JSONiq updates: what is inserted is the value as it was before the updates, and never leads back to itself. */
public class JsonInsertedContentTest {
  private static final QNm D = new QNm("d");

  private static Sequence data(String json) {
    return new Query(json).evaluate(new BrackitQueryContext());
  }

  private static void run(String update, Sequence data) {
    QueryContext ctx = new BrackitQueryContext();
    ctx.bind(D, data);
    new Query("declare variable $d external; " + update).evaluate(ctx);
  }

  private static String print(Sequence data) {
    QueryContext ctx = new BrackitQueryContext();
    ctx.bind(D, data);
    StringWriter out = new StringWriter();
    new Query("declare variable $d external; $d").serialize(ctx, new PrintWriter(out, true));
    return out.toString();
  }

  private static String updated(String json, String update) {
    Sequence data = data(json);
    run(update, data);
    return print(data);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "[1] | append json $d into $d | [1,[1]]",
      "[1] | append json ($d, $d) into $d | [1,[1],[1]]", "[1] | append json [$d] into $d | [1,[[1]]]",
      "[1,2] | insert json $d into $d at position 1 | [1,[1,2],2]",
      "{\"a\":1} | insert json {\"x\":$d} into $d | {\"a\":1,\"x\":{\"a\":1}}",
      "{\"a\":1} | insert json {\"x\":[0,{\"y\":$d}]} into $d | {\"a\":1,\"x\":[0,{\"y\":{\"a\":1}}]}",
      "{\"a\":[]} | append json $d into $d.a | {\"a\":[{\"a\":[]}]}",
      "{\"a\":{}} | insert json {\"b\":$d} into $d.a | {\"a\":{\"b\":{\"a\":{}}}}",
      "{\"a\":1} | replace json value of $d.a with $d | {\"a\":{\"a\":1}}",
      "[[1],2] | replace json value of $d[1] with $d | [[1],[[1],2]]",
      "{\"a\":{\"b\":1}} | replace json value of $d.a.b with $d | {\"a\":{\"b\":{\"a\":{\"b\":1}}}}" })
  public void aValueInsertedIntoItself(String json, String update, String expected) {
    assertEquals(expected, updated(json, update), update);
  }

  /** None of the two updates makes a cycle on its own. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "[[],[]] | (append json $d[0] into $d[1], append json $d[1] into $d[0]) | [[[]],[[]]]",
      "[{},{}] | (insert json {\"a\":$d[0]} into $d[1], insert json {\"b\":$d[1]} into $d[0]) | [{\"b\":{}},{\"a\":{}}]",
      "[[0],[1]] | (replace json value of $d[0][0] with $d[1], replace json value of $d[1][0] with $d[0]) | [[[1]],[[0]]]" })
  public void twoUpdatesThatMakeACycle(String json, String update, String expected) {
    assertEquals(expected, updated(json, update), update);
  }

  /** The updates of a query see the data as it was before them, so what they insert does, too. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "{\"a\":1} | (delete json $d.a, insert json $d into $d) | {\"a\":1}",
      "[{\"a\":1},[]] | (delete json $d[0].a, append json $d[0] into $d[1]) | [{},[{\"a\":1}]]",
      "[{\"a\":1},[]] | (rename json $d[0].a as \"b\", append json $d[0] into $d[1]) | [{\"b\":1},[{\"a\":1}]]",
      "[[1],[]] | (append json 5 into $d[1], append json $d[1] into $d) | [[1],[5],[]]",
      "[[1],[]] | (append json $d[1] into $d, append json 5 into $d[1]) | [[1],[5],[]]",
      "[[1],[]] | (delete json $d[0][0], append json [$d[0]] into $d) | [[],[],[[1]]]" })
  public void insertedContentIsFromBeforeTheUpdates(String json, String update, String expected) {
    assertEquals(expected, updated(json, update), update);
  }

  /** The same updates with the text of the content in its place, which shares nothing with the data. */
  @Test
  public void insertingAValueIsInsertingWhatItReads() {
    Random random = new Random(20270103);
    int changed = 0;
    for (int i = 0; i < 3000; i++) {
      String json = value(random, 3);
      Sequence shared = data(json);
      Sequence separate = data(json);
      List<String> paths = new ArrayList<>();
      paths(shared, "$d", paths);
      if (paths.isEmpty()) {
        continue;
      }
      List<String> byPath = new ArrayList<>();
      List<String> byText = new ArrayList<>();
      for (int j = random.nextInt(3); j >= 0; j--) {
        String target = paths.get(random.nextInt(paths.size()));
        String source = paths.get(random.nextInt(paths.size()));
        String text = print(get(shared, source));
        boolean array = get(shared, target) instanceof Array;
        for (List<String> updates : List.of(byPath, byText)) {
          String content = updates == byPath ? source : text;
          updates.add(array
              ? "append json " + content + " into " + target
              : "insert json {\"n" + j + "\":[" + content + "]} into " + target);
        }
        if (random.nextInt(4) == 0) {
          String delete = "delete json " + target + (array ? "[0]" : ".a");
          if (get(shared, target) instanceof Array a
              ? a.len() > 0
              : ((Object) get(shared, target)).get(new QNm("a")) != null) {
            byPath.add(delete);
            byText.add(delete);
          }
        }
      }
      run("(" + String.join(", ", byPath) + ")", shared);
      run("(" + String.join(", ", byText) + ")", separate);
      assertEquals(print(separate), print(shared), json + " " + byPath);
      changed++;
    }
    assertTrue(changed > 2000);
  }

  private static String value(Random random, int depth) {
    int kind = depth == 0 ? 0 : random.nextInt(4);
    if (kind == 0) {
      return Integer.toString(random.nextInt(10));
    }
    List<String> parts = new ArrayList<>();
    for (int i = random.nextInt(3); i >= 0; i--) {
      parts.add((kind == 1 ? "" : "\"" + "abc".charAt(i) + "\":") + value(random, depth - 1));
    }
    return kind == 1 ? "[" + String.join(",", parts) + "]" : "{" + String.join(",", parts) + "}";
  }

  private static void paths(Sequence value, String path, List<String> paths) {
    if (value instanceof Array array) {
      paths.add(path);
      for (int i = 0; i < array.len(); i++) {
        paths(array.at(i), path + "[" + i + "]", paths);
      }
    } else if (value instanceof Object object) {
      paths.add(path);
      for (int i = 0; i < object.len(); i++) {
        paths(object.value(i), path + "." + object.name(i), paths);
      }
    }
  }

  private static Sequence get(Sequence data, String path) {
    QueryContext ctx = new BrackitQueryContext();
    ctx.bind(D, data);
    return new Query("declare variable $d external; " + path).evaluate(ctx);
  }

  /** A slice is a view of the entries of its array, so inserting one into the other leads back as well. */
  @Test
  public void aSliceAndItsArray() {
    for (boolean sliceIsTarget : new boolean[] { false, true }) {
      for (String position : new String[] { "", " at position 0" }) {
        Array array = (Array) data("[1,2]");
        Array slice = array.range(Int32.ZERO, Int32.ONE);
        assertTrue(slice instanceof DRArray);
        QueryContext ctx = new BrackitQueryContext();
        ctx.bind(D, sliceIsTarget ? slice : array);
        ctx.bind(new QNm("s"), sliceIsTarget ? array : slice);
        new Query("declare variable $d external; declare variable $s external; insert json $s into $d" + position)
                                                                                                                  .evaluate(ctx);
        assertEquals(sliceIsTarget
            ? position.isEmpty() ? "[1,[1,2],2]" : "[[1,2],1,2]"
            : position.isEmpty() ? "[1,2,[1]]" : "[[1],1,2]", print(array));
      }
    }
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "(delete json $d[0], delete json $s[0]) | [3,4]",
      "(delete json $s[0], delete json $t[0]) | [1,4]", "(delete json $s[1], delete json $t[0]) | [1,2,4]",
      "(delete json $s[0], delete json $d[0]) | [3,4]", "(delete json $d[1], delete json $s[0]) | [1,3,4]",
      "(delete json $d[1], replace json value of $s[0] with 9) | [1,3,4]",
      "(delete json $s[0], replace json value of $d[1] with 9) | [1,3,4]",
      "(insert json 9 into $s at position 0, delete json $d[0]) | [9,2,3,4]",
      "(append json 9 into $s, delete json $d[0]) | [2,3,9,4]",
      "(append json 9 into $s, append json 8 into $s) | [1,2,3,9,8,4]",
      "(append json 9 into $d, delete json $s[0]) | [1,3,4,9]",
      "(insert json 9 into $d at position 2, replace json value of $s[1] with 8) | [1,2,9,8,4]" })
  public void aliasedPositionsUseOneSnapshot(String update, String expected) {
    for (boolean nested : new boolean[] { false, true }) {
      Array array = (Array) data("[1,2,3,4]");
      Array parent = nested ? array.range(Int32.ZERO, new Int32(3)) : array;
      QueryContext ctx = new BrackitQueryContext();
      ctx.bind(D, array);
      ctx.bind(new QNm("s"), parent.range(Int32.ONE, new Int32(3)));
      ctx.bind(new QNm("t"), array.range(new Int32(2), new Int32(4)));
      new Query("declare variable $d external; declare variable $s external; declare variable $t external; " + update)
                                                                                                                      .evaluate(ctx);
      assertEquals(expected, print(array));
    }
  }

  @Test
  public void aliasedReplacementsConflictBeforeMutation() {
    Array array = (Array) data("[1,2,3]");
    QueryContext ctx = new BrackitQueryContext();
    ctx.bind(D, array);
    ctx.bind(new QNm("s"), array.range(Int32.ONE, new Int32(3)));
    QueryException error = assertThrows(QueryException.class,
                                        () -> new Query("declare variable $d external; declare variable $s external; "
                                            + "(replace json value of $d[1] with 8, replace json value of $s[0] with 9)").evaluate(ctx));
    assertEquals(io.brackit.query.ErrorCode.JSON_UPDATE_DUPLICATE_REPLACE, error.getCode());
    assertEquals("[1,2,3]", print(array));
  }

  @Test
  public void parsedObjects() {
    Object data = (Object) new FastJSONParser("{\"a\":{\"b\":1},\"c\":2}").parse();
    run("replace json value of $d.c with $d", data);
    assertEquals("{\"a\":{\"b\":1},\"c\":{\"a\":{\"b\":1},\"c\":2}}", print(data));
  }

  /** JSON that has been parsed is changed in place as any other, not in a copy that nobody sees. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "insert json {\"c\":3} into $d | {\"a\":1,\"b\":{},\"c\":3}",
      "insert json {\"c\":3} into $d.b | {\"a\":1,\"b\":{\"c\":3}}", "delete json $d.a | {\"b\":{}}",
      "delete json $d.b | {\"a\":1}", "(delete json $d.a, delete json $d.b) | {}",
      "rename json $d.a as \"c\" | {\"c\":1,\"b\":{}}",
      "(delete json $d.a, insert json {\"a\":2} into $d) | {\"b\":{},\"a\":2}" })
  public void updatesOfParsedObjects(String update, String expected) {
    Sequence data = new FastJSONParser("{\"a\":1,\"b\":{}}").parse();
    run(update, data);
    assertEquals(expected, print(data), update);
  }

  /** Cost: content that none of the updates changes is inserted as it is. */
  @Test
  public void otherContentIsNotCopied() {
    Array data = (Array) data("[[],{\"a\":1},[2],{}]");
    Sequence object = data.at(1);
    Sequence array = data.at(2);
    run("(append json ($d[1], $d[2]) into $d[0], insert json {\"o\":$d[1]} into $d[3])", data);
    assertSame(object, ((Array) data.at(0)).at(0));
    assertSame(array, ((Array) data.at(0)).at(1));
    assertSame(object, ((Object) data.at(3)).get(new QNm("o")));
  }

  /** The updates of two queries cannot make a cycle either. */
  @Test
  public void oneQueryAfterTheOther() {
    Sequence data = data("[[],[]]");
    run("append json $d[0] into $d[1]", data);
    run("append json $d[1] into $d[0]", data);
    assertEquals("[[[]]]", print(((Array) data).at(0)));
  }

  /** A refused list of updates changes nothing, and neither does it leave copies behind. */
  @Test
  public void refusedUpdates() {
    Array data = (Array) data("[{\"a\":1}]");
    Sequence object = data.at(0);
    try {
      run("(append json $d into $d, insert json {\"a\":2} into $d[0])", data);
    } catch (QueryException e) {
      assertEquals("JNUP0006", e.getCode().getLocalName());
    }
    assertEquals("[{\"a\":1}]", print(data));
    assertSame(object, data.at(0));
  }

  @Test
  public void manyTargets() {
    List<Sequence> rows = new ArrayList<>();
    for (int i = 0; i < 100; i++) {
      rows.add(new DArray(Collections.emptyList()));
    }
    Sequence data = new DArray(rows);
    run("for $row at $i in $d[] return append json $d[($i + 1) mod 100] into $row", data);
    assertEquals("[" + "[[]],".repeat(99) + "[[]]]", print(data));
  }
}
