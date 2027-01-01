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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/** XQuery 3.1 §3.9.1.1, §3.9.1.3 and §3.9.3.3 and XQuery Update 3.0 §3.1.1: attributes in the content of a node. */
public class AttributeContentTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    return out.toString();
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "XQTY0024 | <a>x{attribute b {1}}</a>",
      "XQTY0024 | <a><c/>{attribute b {1}}</a>", "XQTY0024 | <a><!--x-->{attribute b {1}}</a>",
      "XQTY0024 | <a>{<c/>}{attribute b {1}}</a>", "XQTY0024 | <a>{text {'x'}}{attribute b {1}}</a>",
      "XQTY0024 | <a>{attribute c {2}}x{attribute b {1}}</a>",
      "XQTY0024 | <a>x{if (1 eq 1) then attribute b {1} else ()}</a>", "XQTY0024 | element a {<c/>, attribute b {1}}",
      "XQTY0024 | <a>{document {'x'}, attribute b {1}}</a>", "XQDY0025 | <a b='1'>{attribute b {1}}</a>",
      "XQDY0025 | element a {attribute b {1}, attribute b {2}}",
      "XQDY0025 | <a>{for $i in 1 to 2 return attribute b {$i}}</a>",
      "XQDY0025 | <a>{attribute b {1}}{attribute b {2}}</a>", "XQST0040 | <a b='1' b='2'/>",
      "XQST0040 | <a b='1' c='2' b='1'/>", "XQST0040 | <a xmlns:p='u' xmlns:q='u' p:b='1' q:b='2'/>",
      "XQST0040 | if (1 eq 2) then <a b='1' b='2'/> else 3", "XQST0022 | <a xmlns='{1}'/>",
      "XPTY0004 | document {attribute b {1}}", "XPTY0004 | document {'x', attribute b {1}}",
      "XPTY0004 | document {if (1 eq 1) then attribute b {1} else ()}",
      "XUTY0004 | copy $c := <a/> modify insert node ('x', attribute b {1}) into $c return $c",
      "XUTY0004 | copy $c := <a><b/></a> modify insert node (<c/>, attribute b {1}) before $c/b return $c",
      "XUTY0004 | copy $c := <a><b/></a> modify replace node $c/b with (<c/>, attribute b {1}) return $c" })
  public void invalidAttributes(String code, String query) {
    QueryException e = assertThrows(QueryException.class, () -> run(query));
    assertEquals(code, e.getCode().getLocalName(), e.getMessage());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "<a>{()}{attribute b {1}}</a> | <a b=\"1\"/>",
      "<a>{''}{attribute b {1}}x</a> | <a b=\"1\">x</a>", "<a>{text {''}}{attribute b {1}}</a> | <a b=\"1\"/>",
      "<a c='2'>{attribute b {1}}{attribute d {3}}</a> | <a c=\"2\" b=\"1\" d=\"3\"/>",
      "element a {attribute b {1}, <c/>} | <a b=\"1\"><c/></a>", "element a {attribute b {1}} | <a b=\"1\"/>",
      "<a xmlns:p='u' p:b='1' b='2'/> | <a xmlns:p=\"u\" p:b=\"1\" b=\"2\"/>",
      "string(copy $c := <a/> modify insert node ('', attribute b {1}) into $c return $c/@b) | 1" })
  public void validAttributes(String query, String expected) {
    assertEquals(expected, run(query));
  }
}
