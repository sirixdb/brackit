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
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/** The slices of an array are those of Python, as the README promises. */
public class ArraySliceTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    try {
      new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
      return out.toString();
    } catch (QueryException e) {
      return e.getCode().toString();
    }
  }

  /** The positions of a slice after the reference of Python: bounds are clamped, and the step counts from the first. */
  private static List<Integer> slice(int length, Integer lower, Integer upper, int step) {
    int min = step > 0 ? 0 : -1;
    int max = step > 0 ? length : length - 1;
    int start = lower == null ? (step > 0 ? 0 : length - 1) : clamp(lower, length, min, max);
    int end = upper == null ? (step > 0 ? length : -1) : clamp(upper, length, min, max);
    List<Integer> positions = new ArrayList<>();
    for (int i = start; step > 0 ? i < end : i > end; i += step) {
      positions.add(i);
    }
    return positions;
  }

  private static int clamp(int bound, int length, int min, int max) {
    return Math.min(Math.max(bound < 0 ? bound + length : bound, min), max);
  }

  @Test
  public void allSmallSlices() {
    Integer[] bounds = { null, -6, -4, -3, -2, -1, 0, 1, 2, 3, 4, 6 };
    Integer[] steps = { null, 1, 2, 3, 7, -1, -2, -3, -7 };
    for (int length = 0; length < 5; length++) {
      List<Integer> entries = IntStream.range(0, length).boxed().toList();
      for (Integer lower : bounds) {
        for (Integer upper : bounds) {
          StringBuilder query = new StringBuilder("let $a := " + entries + " return (");
          List<String> expected = new ArrayList<>();
          for (Integer step : steps) {
            query.append(step == steps[0] ? "" : ", ").append("$a[").append(lower == null ? "" : lower).append(':');
            query.append(upper == null ? "" : upper).append(step == null ? "" : ":" + step).append(']');
            expected.add(slice(length, lower, upper, step == null ? 1 : step).toString().replace(" ", ""));
          }
          query.append(')');
          assertEquals(String.join(" ", expected), run(query.toString()), query.toString());
        }
      }
    }
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "[1,2,3][::0] | err:FORG0006", "[1,2,3][0:2:0] | err:FORG0006",
      "[1,2,3]['a':] | err:XPTY0004", "[1,2,3][0:'a'] | err:XPTY0004", "[1,2,3][:'a'] | err:XPTY0004",
      "[1,2,3][0:'a':-1] | err:XPTY0004", "[1,2,3][::1.5] | err:XPTY0004", "{'a': 1}[0:1] | err:XPTY0004",
      "[1,2,3][0:99999999999] | [1,2,3]", "[1,2,3][99999999999:] | []", "[1,2,3][0:3:4294967297] | [1]",
      "[1,2,3][-99999999999999999999:] | [1,2,3]", "[1,2,3][():2] | [1,2]", "count(()[1:2]) | 0",
      "[1,=(2,3),4][1:3] | [2,3]", "[1,2,3][1:2][0] | 2" })
  public void boundsOfOtherTypes(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** The names and functions of a bound have to be resolved like all others. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "[1,2,3][0:count((1,2))] | [1,2]", "[1,2,3][::count((1,2))] | [1,3]",
      "declare function local:f() {1}; [1,2,3][local:f():] | [2,3]", "[1,2,3][:(function() {1})()] | [1]",
      "[1,2,3][::$x] | err:XPST0008", "[1,2,3][0:1:local:g()] | err:XPST0017",
      "for $i in (1,2) return [1,2,3][$i:] | [2,3] [3]", "{'a': [1,2,3][0:2]} | {\"a\":[1,2]}" })
  public void expressionsAsBounds(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
