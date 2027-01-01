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

/** XQuery 3.1 §3.15: a try/catch expression catches the errors of its try clause, and has a scope of its own. */
public class TryCatchTest {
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
  @CsvSource(delimiter = '|', value = { "try {1 div 0} catch * {3} | 3", "try {(1, 2 div 0)} catch * {3} | 3",
      "try {for $v in (1,0) return 1 div $v} catch err:FOAR0001 {0} | 0",
      "try {let $v := 1 return $v div 0} catch * {3} | 3", "try {(1 to 3)} catch * {4} | 1 2 3",
      "count(try {()} catch * {4}) | 0", "count(try {(1 to 5)} catch * {4}) | 5",
      "try {try {(1, 2 div 0)} catch err:XPTY0004 {3}} catch err:FOAR0001 {4} | 4",
      "try {for $v in (1,0) return 1 div $v} catch err:XPTY0004 {0} | err:FOAR0001" })
  public void errorsOfLazySequencesAreCaught(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "try {1 div 0} catch * {for $v in (1,2) where $v eq 1 return $v} | 1",
      "for $z in (1,2) return try {1 div 0} catch * {for $v in (1,2) where $v eq $z return $v} | 1 2",
      "try {error(xs:QName('a'), 'b', (1,2))} catch * {for $v in (1,2,3) where $v = $err:value return $v} | 1 2",
      "try {error(xs:QName('a'), 'b')} catch * {for $v in (1,2) where empty($err:value) return $v} | 1 2",
      "try {1 div 0} catch * {for $v in (1,2) for $w in (1,2) where $v eq $w return $w} | 1 2",
      "try { 1 + 'a' } catch * { for $i in (1, 2) where $err:code eq xs:QName('err:XPTY0004') and $i eq 2 return $i } | 2" })
  public void filtersInTheCatchClause(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
