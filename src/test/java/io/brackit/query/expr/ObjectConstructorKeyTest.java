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
package io.brackit.query.expr;

import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.ErrorCode;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.Atomic;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.object.ArrayObject;
import io.brackit.query.jsonitem.object.CompactObject;

/**
 * The keys of a constructed object. JSONiq Extension to XQuery, "Object construction": the key of a pair is atomized
 * and cast to xs:string.
 */
public class ObjectConstructorKeyTest {
  static String result(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query(query).serialize(new BrackitQueryContext(), writer);
    writer.flush();
    return out.toString();
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      {true: 1}                      | {"true":1}
      {false: 1}                     | {"false":1}
      {null: 1}                      | {"null":1}
      {true(): 1}                    | {"true":1}
      {true: 1}.true                 | 1
      {null: 1}.null                 | 1
      {1: 1}                         | {"1":1}
      {1.50: 1}                      | {"1.5":1}
      {1e0: 1}                       | {"1":1}
      {xs:double("INF"): 1}          | {"INF":1}
      {xs:date("2020-01-01"): 1}     | {"2020-01-01":1}
      {xs:anyURI("a/b"): 1}          | {"a/b":1}
      {xs:untypedAtomic("a"): 1}     | {"a":1}
      {xs:QName("a"): 1}             | {"a":1}
      {<k>a<b>c</b></k>: 1}          | {"ac":1}
      {<k a="b"/>/@a: 1}             | {"b":1}
      {concat("a","b"): 1, "c": ()}  | {"ab":1,"c":null}
      for $i in 1 to 2 return {$i: $i} | {"1":1} {"2":2}
      """)
  public void anyAtomicItemIsAKey(String query, String expected) {
    assertEquals(expected, result(query));
  }

  /** A projection keeps the name of each field that it selects, by key or by position. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      {"a":1,"b":2,"c":3}{2}     | {"c":3}
      {"a":1,"b":2,"c":3}{2,0}   | {"c":3,"a":1}
      {"a":1,"b":2,"c":3}{"c",1} | {"c":3,"b":2}
      {"a":1,"b":2,"c":3}.(2)    | 3
      """)
  public void aFieldCanBeSelectedByPosition(String query, String expected) {
    assertEquals(expected, result(query));
  }

  @ParameterizedTest
  @ValueSource(strings = { "{\"a\":1}{1}", "{\"a\":1}{-1}", "{\"a\":1}.(1)", "{\"a\":1}.(-1)" })
  public void aPositionWithoutAFieldIsAnError(String query) {
    assertEquals(ErrorCode.ERR_INVALID_ARGUMENT_TYPE,
                 assertThrows(QueryException.class, () -> result(query)).getCode());
  }

  @Test
  public void aPositionWithoutAnEntryIsAnError() {
    QNm[] names = { new QNm("a") };
    Sequence[] values = { new Int32(1) };
    Array slice = new DArray(List.of(new Int32(1), new Int32(2))).range(new Int32(1), new Int32(2));
    assertEquals(new Int32(2), slice.at(0));
    for (int position : new int[] { -1, 1 }) {
      Int32 index = new Int32(position);
      for (Object object : new Object[] { new ArrayObject(names, values), new CompactObject(names, values) }) {
        assertRefused(() -> object.name(position));
        assertRefused(() -> object.name(index));
        assertRefused(() -> object.value(position));
        assertRefused(() -> object.value(index));
      }
      assertRefused(() -> slice.at(position));
      assertRefused(() -> slice.at(index));
    }
  }

  /** JSONiq jn:project: the result has each field once, where it is named first. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '~', value = { "{'a':1,'b':2}{'a','a'} | {\"a\":1}",
      "{'a':1,'b':2}{a,b,a} | {\"a\":1,\"b\":2}", "{'a':1,'b':2}{b,a,'b'} | {\"b\":2,\"a\":1}",
      "{'a':1,'b':2}{0,'a',1} | {\"a\":1,\"b\":2}", "{'a':1,'b':2}{'b',1,1,0} | {\"b\":2,\"a\":1}",
      "let $f := 'a' return {'a':1,'b':2}{$f,b,a} | {\"a\":1,\"b\":2}",
      "let $f := 'a' return {'a':1,'b':2}{$f,b,$f} | {\"a\":1,\"b\":2}",
      "for $f in ('a','b') return {'a':1,'b':2}{$f,a} | {\"a\":1} {\"b\":2,\"a\":1}",
      "{'a':1,'b':2}{a,b} | {\"a\":1,\"b\":2}", "{'a':(),'b':2}{a,a} | {\"a\":null}" })
  public void aFieldNamedTwiceIsOneField(String query, String expected) {
    assertEquals(expected, result(query), query);
  }

  /** Names that the query spells out are compared once and not for each row. */
  @Test
  public void constantNamesAreNotSearchedForEachRow() {
    Class<?> withoutSearch = ProjectionExpr.class;
    Str a = new Str("a");
    Str b = new Str("b");
    assertEquals(withoutSearch, ProjectionExpr.of(null, new Expr[] { a, b }).getClass());
    for (Expr[] fields : new Expr[][] { { a, a }, { a, new Int32(1) }, { a, new EmptyExpr() } }) {
      assertNotEquals(withoutSearch, ProjectionExpr.of(null, fields).getClass());
    }
  }

  @Test
  public void aChangedObjectIsTheSameObject() {
    QNm a = new QNm("a");
    QNm b = new QNm("b");
    Object object = new CompactObject(new QNm[] { a }, new Sequence[] { new Int32(1) });
    assertSame(object, object.insert(b, new Int32(2)));
    assertEquals(2, object.len());
    assertSame(object, object.remove(a));
    assertSame(object, object.remove(a));
    assertSame(object, object.remove(0));
    assertEquals(0, object.len());
  }

  private static void assertRefused(Executable access) {
    assertEquals(ErrorCode.ERR_INVALID_ARGUMENT_TYPE, assertThrows(QueryException.class, access).getCode());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      XPTY0004 | {(): 1}
      XPTY0004 | {<a/>/b: 1}
      XPTY0004 | {("a","b"): 1}
      XPTY0004 | {["a"]: 1}
      XPTY0004 | {{"a":1}: 1}
      BIEX0002 | {true: 1, "true": 2}
      BIEX0002 | {"1": 1, 1: 2}
      """)
  public void aKeyIsASingleAtomicItem(String code, String query) {
    assertEquals(code, assertThrows(QueryException.class, () -> result(query)).getCode().getLocalName());
  }

  @Test
  public void fieldsByPosition() {
    QNm[] names = { new QNm("a"), new QNm("b") };
    Sequence[] values = { new Int32(1), new Int32(2) };
    for (Object object : new Object[] { new ArrayObject(names, values), new CompactObject(names, values) }) {
      for (int i = 0; i < 2; i++) {
        assertEquals(names[i], object.name(i));
        assertEquals(names[i], object.name(new Int32(i)));
        assertEquals(values[i], object.value(i));
        assertEquals(values[i], object.value(new Int32(i)));
      }
    }
  }

  /** Names with the same hash, as Aa and BB, and more names than the 64 bits that stand for them. */
  @Test
  public void randomFieldsGiveEachNameOnce() {
    Random random = new Random(6);
    for (int i = 0; i < 300; i++) {
      int size = 1 + random.nextInt(i % 10 == 0 ? 90 : 8);
      List<String> names = new ArrayList<>();
      for (int k = 0; k < size; k++) {
        names.add(k % 3 == 0 ? (random.nextBoolean() ? "Aa" : "BB") + k / 6 : "n" + k);
      }
      names = new ArrayList<>(new LinkedHashSet<>(names));
      String object = names.stream().map(name -> "'" + name + "': '" + name + "'").collect(joining(", ", "{", "}"));
      List<String> fields = new ArrayList<>();
      Set<String> expected = new LinkedHashSet<>();
      for (int k = 1 + random.nextInt(2 * size); k > 0; k--) {
        int position = random.nextInt(names.size());
        String name = names.get(position);
        fields.add(switch (random.nextInt(3)) {
          case 0 -> "" + position;
          case 1 -> "($p || '" + name + "')";
          default -> "'" + name + "'";
        });
        expected.add(name);
      }
      String query = "let $p := '' return " + object + fields.stream().collect(joining(", ", "{", "}"));
      assertEquals(expected.stream().map(name -> '"' + name + "\":\"" + name + '"').collect(joining(",", "{", "}")),
                   result(query),
                   query);
    }
  }

  /** Cost: the names of a projection are compared only if they may be equal. */
  @Test
  public void namesThatDifferAreNotCompared() {
    AtomicInteger comparisons = new AtomicInteger();
    String[] names = { "a", "b", "Aa", "BB" }; // the last two have one hash code
    QNm[] counted = new QNm[names.length];
    for (int i = 0; i < names.length; i++) {
      counted[i] = new QNm(names[i]) {
        @Override
        public int atomicCmpInternal(Atomic other) {
          comparisons.incrementAndGet();
          return super.atomicCmpInternal(other);
        }
      };
    }
    Sequence[] values = { Int32.ZERO, Int32.ONE, Int32.ZERO, Int32.ONE };
    ArrayObject object = new ArrayObject(counted, values);
    comparisons.set(0);
    Expr[] positions = { new Int32(0), new Int32(1), new Int32(2) };
    Object selected = (Object) ProjectionExpr.of(object, positions).evaluateToItem(null, null);
    assertEquals(3, selected.len());
    assertEquals(0, comparisons.get());
    Expr[] collision = { new Int32(2), new Int32(3) };
    assertEquals(2, ((Object) ProjectionExpr.of(object, collision).evaluateToItem(null, null)).len());
    assertEquals(1, comparisons.get());
  }
}
