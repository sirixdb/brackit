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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/** XQuery 3.1 §3.3.1.1: the last step of a path returns nodes only, or no nodes at all. */
public class PathStepItemsTest {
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
  @CsvSource(delimiter = '|', value = { "<x/>/{'a': 1} | {\"a\":1}",
      "<x><y a='1'/><y a='2'/></x>/y/{'v': string(@a)} | {\"v\":\"1\"} {\"v\":\"2\"}",
      "<x><y/><y/></x>/y/([1], 2) | [1] 2 [1] 2", "<x><y/></x>//{'a': 1} | {\"a\":1} {\"a\":1}",
      "count(<x/>/(function() {1}, [1], 3)) | 3", "<x/>/(function() {1}) instance of item() | true",
      "<x/>/({'a': 1}, [2], 3) | {\"a\":1} [2] 3", "<x/>/3 | 3", "count(<x/>/({'a': 1}, <b/>)) | err:XPTY0018",
      "<x/>/(<b/>, {'a': 1}) | err:XPTY0018", "<x/>/(<b/>, [1]) | err:XPTY0018", "<x/>/({'a': 1})/a | err:XPTY0019",
      "<x/>/{'a': 1}/{'b': 2} | err:XPTY0019", "<x><y/></x>/y/{'a': 1}.a | 1", "reverse([1, 2]) | [1,2]",
      "<x/>/[1, 2] | [1,2]", "<x/>/[] | []", "count(<x/>/[1, 2]) | 1", "<x><y/><y/></x>/y/[1, 2] | [1,2] [1,2]",
      "let $a := [1, 2] return <x/>/$a | [1,2]", "let $o := {'a': [1, 2]} return <x/>/$o.a | [1,2]",
      "declare function local:f() { [1, 2] }; <x/>/local:f() | [1,2]", "<x/>/jn:parse('[1, 2]') | [1,2]",
      "<x/>/[[1], [2]][0] | [1]", "<x/>/[<y/>]/z | err:XPTY0019", "count(<x><y/></x>/y/string()) | 1",
      "<x/>/(1, 2) | 1 2", "<x a='1'/>/@a/string($$) | 1", "count(<x/>/y/[1]) | 0", "reverse((1, 2, 3)) | 3 2 1",
      "count(reverse(())) | 0", "reverse(1) | 1", "<x><a/><b/></x>/(b, a)/name() | a b",
      "<x><a/><b/></x>/(b, a, b) | <a/><b/>",
      "let $x := <x><y><a/><b/></y><y><a/><b/></y></x> return $x/y/(b, a)/name() | a b a b",
      "<x/>/(position(), last(), name($$)) | 1 1 x", "<x><y/><y/></x>/y/(position(), last(), name($$)) | 1 2 y 2 2 y",
      "<x><y><b/></y></x>/y/(b, 1)/c | err:XPTY0018", "<x><y><b/></y></x>/y/(1, b)/c | err:XPTY0019" })
  public void itemsThatAreNoNodes(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
