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

/** XQuery 3.1 §3.18.2: an empty operand is a sequence like others. A lookup of a missing field returns null for it. */
public class EmptyOperandTest {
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
  @CsvSource(delimiter = '|', value = { "typeswitch ({}.a) case xs:integer return 1 default return 2 | 2",
      "typeswitch ({}.a) case empty-sequence() return 1 default return 2 | 1",
      "typeswitch ({}.a) case $x as xs:integer? return count($x) default return 2 | 0",
      "typeswitch ({}.a) case xs:integer return 1 default $x return count($x) | 0",
      "typeswitch ({'a':1}.a) case xs:integer return 1 default return 2 | 1", "{ {}.a } | {}",
      "{ {}.a, 'b':1 } | {\"b\":1}", "{ {'a':1}, {}.a, {'b':2} } | {\"a\":1,\"b\":2}", "count(jn:keys({}.a)) | 0",
      "count(jn:keys([{}].a)) | 0", "jn:keys({'b':1}) | b",
      "let $x := ({'a':1},{'b':2,'c':3}) return {$x} | {\"a\":1,\"b\":2,\"c\":3}", "let $x := () return {$x} | {}" })
  public void missingFieldsAreEmpty(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
