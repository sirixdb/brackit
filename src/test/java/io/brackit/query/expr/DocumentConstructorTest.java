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

public class DocumentConstructorTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    return out.toString();
  }

  /** XQuery 3.1 §3.9.3.3: the content is the value of the expression, whatever variables it binds. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '"', value = { "for $t in ('x', 'y') return $t | x y",
      "let $t := 5 return $t | 5", "let $t := <a>b</a> return $t | b", "let $t := 1 let $u := 2 return ($u, $t) | 2 1",
      "for $t at $p in ('x', 'y') return ($p, $t) | 1 x 2 y", "for $t in (2, 1) order by $t return $t | 1 2",
      "some $t in (1, 2) satisfies $t eq 2 | true", "<a><b>1</b></a>/b/text() | 1",
      "try { error() } catch * { $err:code } | FOER0000",
      "typeswitch (1) case $t as xs:integer return $t default return 0 | 1",
      "text {for $t in ('x', 'y') return $t} | x y", "element a {for $t in ('x', 'y') return $t} | x y",
      "document {for $t in ('x', 'y') return $t} | x y" })
  public void contentWithVariables(String content, String expected) {
    assertEquals(expected, run("string(document {" + content + "})"));
    assertEquals(expected + "|" + expected,
                 run("string-join(for $o in 1 to 2 return string(document {" + content + "}), '|')"));
    String afterVariable = run("let $o := 7 return string(document {($o, " + content + ")})");
    assertEquals(expected, afterVariable.replaceFirst("^7 ?", ""));
  }
}
