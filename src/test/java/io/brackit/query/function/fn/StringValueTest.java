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
package io.brackit.query.function.fn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Function;
import io.brackit.query.module.Functions;

public class StringValueTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    return out.toString();
  }

  /** JSONiq: an object or an array has no string value. F&O 3.1 §2.3: neither has a function. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "jerr:JNTY0024 | string([1])", "jerr:JNTY0024 | string([])",
      "jerr:JNTY0024 | string({})", "jerr:JNTY0024 | string({\"a\":1})", "jerr:JNTY0024 | string([[1]][0])",
      "jerr:JNTY0024 | for $x in (1, [2]) return string($x)", "err:FOTY0014 | string(function($x) {$x})" })
  public void noStringValue(String code, String query) {
    QueryException e = assertThrows(QueryException.class, () -> run(query));
    assertEquals(code, e.getCode().toString(), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "string(1.50) | 1.5", "string(true()) | true", "string(null) | null",
      "string-length(string(())) | 0", "string(<a>b<c>d</c></a>) | bd", "string([1][0]) | 1",
      "string({\"a\":\"b\"}.a) | b" })
  public void stringValue(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** No function answers an object or an array in one of its arguments with an internal exception. */
  @Test
  public void everyFunctionRefusesJsonWithAnError() {
    TreeSet<String> calls = new TreeSet<>();
    for (Map.Entry<QNm, Function[]> entry : new Functions().getPredefinedFunctions().entrySet()) {
      if (entry.getKey().getPrefix().equals("fn")) {
        for (Function function : entry.getValue()) {
          int arity = function.getSignature().getParams().length;
          for (int i = 0; i < arity; i++) {
            for (String json : new String[] { "[1]", "{\"a\":1}", "([1], {})" }) {
              for (String other : new String[] { "1", "'a'", "()" }) {
                String[] arguments = new String[arity];
                Arrays.fill(arguments, other);
                arguments[i] = json;
                calls.add(entry.getKey() + "(" + String.join(", ", arguments) + ")");
              }
            }
          }
        }
      }
    }
    assertTrue(calls.size() > 500);
    for (String call : calls) {
      try {
        run(call);
      } catch (QueryException e) {
        // an error of the query
      } catch (RuntimeException e) {
        throw new AssertionError(call, e);
      }
    }
  }
}
