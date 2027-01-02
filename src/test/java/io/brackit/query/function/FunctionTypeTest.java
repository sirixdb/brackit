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
package io.brackit.query.function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.jdm.Signature;
import io.brackit.query.jdm.type.AnyFunctionType;
import io.brackit.query.jdm.type.FunctionType;
import io.brackit.query.jdm.type.ItemType;
import io.brackit.query.jdm.type.SequenceType;

/**
 * XQuery 3.1 §2.5.5.3: <code>function(*)</code> matches each function, and arrays and objects, which can be called too.
 */
public class FunctionTypeTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    try {
      new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
      return out.toString();
    } catch (QueryException e) {
      return e.getCode().toString();
    }
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "1 instance of function(*) | false", "<a/> instance of (function(*)) | false",
      "fn:sum(?) instance of function(*) | true", "function() {1} instance of function(*) | true",
      "[1] instance of function(*) | true", "{'a':1} instance of function(*) | true",
      "() instance of function(*) | false", "() instance of function(*)? | true",
      "(function() {1}, 1) instance of function(*)+ | false", "(function() {1}, [1]) instance of function(*)+ | true",
      "0 treat as function(*) | err:XPDY0050", "(function($x) {$x} treat as function(*))(2) | 2",
      "typeswitch (function() {1}) case function(*) return 1 default return 2 | 1" })
  public void testsForAnyFunction(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "declare function local:f($f as function(*)) { $f(1) }; local:f(function($x) {$x + 1}) | 2",
      "declare function local:f($f as function(*)) { $f(1) }; local:f([5,6]) | 6",
      "declare function local:f($f as function(*)) { $f(1) }; local:f(2) | err:XPTY0004",
      "declare function local:f($f as function(*)?) { count($f) }; local:f(()) | 0",
      "declare function local:f() as function(*) { function() {3} }; local:f()() | 3",
      "declare function local:f() as function(*) { 1 }; local:f() | err:XPTY0004" })
  public void functionsAsParametersAndResults(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "function() {1} instance of %local:a function(*) | true",
      "1 instance of %local:a %local:b('x') function(*) | false", "1 instance of updating function(*) | false",
      "1 instance of %a function(*) | false", "1 instance of %fn:a('x') function(*) | err:XQST0045" })
  public void annotationsOfATest(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "function() {1} | err:SENR0001", "[function() {1}] | err:SENR0001" })
  public void functionsAreNotSerialized(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @Test
  public void typesAreReadable() {
    QueryException e = assertThrows(QueryException.class,
                                    () -> new Query("declare function local:f($f as xs:integer) { $f }; "
                                        + "local:f(function() {1})").execute(new BrackitQueryContext()));
    assertEquals("FOTY0012", e.getCode().getLocalName());
    assertEquals("function(*)", new AnyFunctionType().toString());
    assertEquals("function() : item()*", new FunctionType(new Signature(SequenceType.ITEM_SEQUENCE)).toString());
  }

  @Test
  public void kindOfTheType() {
    final ItemType type = new AnyFunctionType();
    assertTrue(type.isFunction());
    assertFalse(type.isAnyItem() || type.isAtomic() || type.isNode() || type.isArray() || type.isObject() || type
                                                                                                                 .isJsonItem()
        || type.isStructuredItem());
  }
}
