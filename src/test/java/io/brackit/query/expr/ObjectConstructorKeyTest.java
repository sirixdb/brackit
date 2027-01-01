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

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
}
