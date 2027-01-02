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
package io.brackit.query.operator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Random;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/** F&O 3.1 §14.4: the second argument of an aggregate is the sum of no items, or the collation. */
public class AggregateArgumentTest {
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
  @CsvSource(delimiter = '|', value = {
      "for $v in (1,2) let $g := 1 let $e := () group by $g return fn:sum($e, 'none') | none",
      "for $v in (1,2) let $g := 1 group by $g return fn:sum($v, 'none') | 3",
      "for $v in (1,2) let $g := 1 group by $g return fn:sum($v) | 3",
      "for $v in (1,2) let $g := 1 group by $g return fn:max($v, 'u') | err:FOCH0002",
      "for $v in (1,2) let $g := 1 group by $g return fn:sum($v, $v) | err:XPTY0004",
      "for $x in (1,2) let $s := (for $y in (1,2,2) where $y eq $x + 1 return $y) return fn:sum($s, 'none') | 4 none",
      "for $x in (1,2) let $s := (for $y in (1,2,2) where $y eq $x + 1 return $y) return fn:sum($s) | 4 0",
      "for $a in (1,2,3) let $b := (for $c in (2,3,3) where $c eq $a return $c) return fn:sum($b, 'none') | none 2 6",
      "for $a in (1,2,3) let $b := (for $c in (2,3,3) where $c eq $a return $c) return fn:sum($b) | 0 2 6",
      "for $v in (1,2) let $g := 1 group by $g return ($v) | 1 2",
      "for $a in (1,2,3) let $b := for $c in (2,3,3) where $c eq $a return $c return fn:sum($b, 'none') | none 2 6",
      "for $a in (1,2,3) let $b := for $c in (2,3,3) where $c eq $a return $c return fn:max($b, 'u') | err:FOCH0002" })
  public void theSecondArgumentIsKept(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "for $v in (1,2) let $g := 1 let $e := () group by $g return fn:sum($e) | 0",
      "for $v in (1,2) let $g := 1 let $e := () group by $g return fn:sum($e) + 1 | 1",
      "for $v in (1,2) let $g := 1 let $e := () group by $g return (fn:count($e), fn:sum($e), fn:avg($e), fn:min($e)) | 0 0",
      "for $a in (1,2,3) let $b := for $c in (2,3,3) where $c eq $a return $c return fn:sum($b) | 0 2 6",
      "for $a in (1,2) let $b := for $c in (2,3) where $c eq $a return $c return fn:count(fn:avg($b)) | 0 1" })
  public void theSumOfNoItemsIsZero(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** An aggregate of a parenthesized variable is not computed together with the groups. */
  @Test
  public void aggregatesOfGroupsAreThoseOfTheirItems() {
    Random random = new Random(17);
    for (int i = 0; i < 500; i++) {
      String outer = numbers(random);
      String inner = numbers(random);
      for (String clauses : new String[] { "for $a in " + outer + " let $b := for $c in " + inner
          + " where $c eq $a return $c * 2", "for $a in " + outer
              + " let $b := $a[?$$ gt 2] let $g := $a mod 3 group by $g" }) {
        for (String function : new String[] { "count", "sum", "avg", "min", "max" }) {
          String query = clauses + " return (fn:" + function + "(%s), ';')";
          assertEquals(run(query.formatted("($b)")), run(query.formatted("$b")), query);
        }
      }
    }
  }

  private static String numbers(Random random) {
    return random.ints(random.nextInt(6), 1, 6).mapToObj(Integer::toString).collect(Collectors.joining(",", "(", ")"));
  }
}
