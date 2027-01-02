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

/** XQuery 3.1 §3.17: the condition of a quantified expression is an expression as any other. */
public class QuantifiedExprTest {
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
  @CsvSource(delimiter = '|', value = { "some $x in (1,2) satisfies (for $v in (1,2) where $v eq $x return $v) | true",
      "every $x in (1,2) satisfies exists(for $v in (2,3) where $v eq $x return $v) | false",
      "every $x in (1,2), $y in (1,2) satisfies exists(for $v in (2,3,4) where $v eq $x + $y return $v) | true",
      "for $z in (1,2) return (some $x in (1,2) satisfies exists(for $v in (1,2) for $w in (1,2) where $v eq $w and $v eq $z + $x return $v)) | true false",
      "some $x in (1,2) satisfies (let $v := $x where $v eq 2 return $v) | true",
      "some $x in (for $v in (1,2) where $v eq 2 return $v) satisfies $x eq 2 | true" })
  public void filtersInTheCondition(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
