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
package io.brackit.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.jdm.Sequence;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.util.serialize.StringSerializer;

/** XQuery 3.1 §2.3.1: a limit of the implementation is reported as an error, which has a code. */
public class DeepNestingTest {
  private static final int DEPTH = 50_000;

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
  @ValueSource(strings = { "declare function local:f($x) {1 + local:f($x + 1)}; local:f(1)",
      "declare function local:f($x) {($x, local:f($x + 1))}; local:f(1)",
      "declare function local:f($x) {($x, local:f($x + 1))}; count(local:f(1))",
      "declare function local:f($x) {[local:f($x)]}; local:f(1)",
      "let $f := function($f, $x) {1 + $f($f, $x)} return $f($f, 1)" })
  public void endlessRecursion(String query) {
    assertEquals("bit:BIDY0006", run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "declare function local:f($x) {1 + local:f($x)}; try {local:f(1)} catch * {3} | 3",
      "declare function local:f($x) {1 + local:f($x)}; try {local:f(1)} catch bit:BIDY0006 {4} | 4",
      "declare function local:f($x) {1 + local:f($x)}; try {local:f(1)} catch err:FOAR0001 {5} | bit:BIDY0006" })
  public void endlessRecursionIsCaught(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "(|1|)", "[||]", "{'a':|1|}", "<a>||</a>", "'if (1) then 1 else '|2|''",
      "''|1|+1", "''|{}|.a", "''|1|' and 1'", "'let $a := 1 '|return 1|''" })
  public void deepQueries(String open, String middle, String close) {
    String query = open.repeat(DEPTH) + (middle == null ? "" : middle) + close.repeat(DEPTH);
    assertEquals("bit:BIDY0006", run(query), open + middle + close);
  }

  @Test
  public void deepValues() {
    Sequence array = new DArray(List.of());
    for (int i = 0; i < DEPTH; i++) {
      array = new DArray(List.of(array));
    }
    Sequence value = array;
    StringSerializer serializer = new StringSerializer(new PrintWriter(new StringWriter()));
    QueryException e = assertThrows(QueryException.class, () -> serializer.serialize(value));
    assertEquals(ErrorCode.BIT_DYN_RT_STACK_OVERFLOW, e.getCode());
  }

  @Test
  public void deepUpdates() {
    StackOverflowError cause = new StackOverflowError();
    QueryException e = assertThrows(QueryException.class,
                                    () -> new QueryExecution(new BrackitQueryContext()).run(() -> {
                                      throw cause;
                                    }));
    assertEquals(ErrorCode.BIT_DYN_RT_STACK_OVERFLOW, e.getCode());
    assertSame(cause, e.getCause());
  }
}
