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

/**
 * XQuery 3.1 §3.18: <code>instance of</code> and <code>treat as</code> check the value of their operand. An error that
 * the operand raises is not an answer.
 */
public class TypeErrorsOfOperandsTest {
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
  @CsvSource(delimiter = '|', value = { "fn:string((1, 2)) instance of xs:string | err:XPTY0004",
      "(1, 'a' + 1) instance of xs:integer* | err:XPTY0004",
      "(for $i in (1, 2) return if ($i eq 2) then 1 + 'a' else $i) instance of xs:integer+ | err:XPTY0004",
      "(1 + 'a') instance of xs:string | err:XPTY0004", "(1, 2) instance of xs:integer+ | true",
      "(1, 2) instance of xs:integer | false", "(1, 2) instance of xs:integer? | false",
      "(1, 2) instance of empty-sequence() | false", "(1, 'a') instance of xs:integer* | false",
      "('a', 1) instance of xs:integer* | false", "1 instance of empty-sequence() | false",
      "1 instance of xs:integer? | true", "() instance of xs:integer | false", "() instance of xs:integer+ | false",
      "() instance of xs:integer? | true", "() instance of empty-sequence() | true",
      "(1, 2)[?$$ eq 3] instance of xs:integer | false", "(1, 2)[?$$ eq 3] instance of xs:integer* | true",
      "(1, 2)[?$$ eq 3] instance of empty-sequence() | true", "(1, 2)[?$$ eq 2] instance of xs:integer | true",
      "{}.a instance of xs:integer | false", "{}.a instance of xs:integer? | true" })
  public void instanceOf(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "fn:string((1, 2)) treat as xs:string | err:XPTY0004",
      "count((for $i in (1, 2) return if ($i eq 2) then 1 + 'a' else $i) treat as xs:integer+) | err:XPTY0004",
      "(1 + 'a', 1) treat as xs:integer+ | err:XPTY0004", "(1, 2) treat as xs:integer+ | 1 2",
      "count((1, 'a') treat as xs:integer+) | err:XPDY0050", "(1, 2) treat as xs:integer | err:XPDY0050",
      "((1, 2) treat as xs:integer) + 1 | err:XPDY0050", "concat(1 treat as xs:string, 'a') | err:XPDY0050",
      "1 treat as xs:string | err:XPDY0050", "() treat as xs:integer | err:XPDY0050",
      "((() treat as xs:integer)) + 1 | err:XPDY0050", "1 treat as empty-sequence() | err:XPDY0050",
      "(1, 2)[?$$ eq 3] treat as xs:integer+ | err:XPDY0050", "count((1, 2)[?$$ eq 3] treat as item()*) | 0",
      "(1 treat as xs:integer) + 1 | 2", "((1, 2)[?$$ eq 2] treat as xs:integer) + 1 | 3",
      "(1 treat as xs:integer+) + 1 | 2", "((1, 'a') treat as xs:integer+) + 1 | err:XPDY0050",
      "count((() treat as xs:integer*) + 1) | 0", "(() treat as xs:integer+) + 1 | err:XPDY0050" })
  public void treatAs(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
