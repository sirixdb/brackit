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
package io.brackit.query.function;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/** XQuery 3.1 §3.1.7: an inline function has a closure with the variables that are in scope where it is written. */
public class InlineFunctionTest {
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
  @CsvSource(delimiter = '|', value = { "let $y := 5 let $f := function($x) {$x + $y} let $z := 3 return $f($z) | 8",
      "declare function local:mk($n) { function($x) {$x + $n} }; local:mk(3)(4) | 7",
      "declare function local:mk($n) { function($x) {$x + $n} }; let $a := 1 let $f := local:mk(3) return $f(4) | 7",
      "declare function local:ap($f, $v) { $f($v) }; let $y := 5 return local:ap(function($x) {$x + $y}, 1) | 6",
      "declare function local:ap($p, $q, $f) { $f($p) }; let $y := 5 return local:ap(7, 8, function($x) {$x - $y}) | 2",
      "let $fs := (for $i in (1,2) return function($x) {$x + $i}) return for $f in $fs return $f(10) | 11 12",
      "let $a := 1 let $b := 2 let $f := function($x) {function($y) {$a + $x + $y}} return $f(10)(100) | 111",
      "let $n := 2 let $f := function($a, $b) {$a * $b + $n} let $g := $f(?, 10) return $g(3) | 32",
      "let $n := 2 return (1,2,3)[?(function($x) {$x eq $n})($$)] | 2",
      "for $x in (1,2) for $y in (1,2) where (function($a) {$a eq $y})($x) return $x | 1 2",
      "declare variable $g := 7; let $v := 1 return (function() {$g + $v})() | 8",
      "let $a := 1 let $b := 2 let $c := 3 return (function($x) {$c * $x + $a})(10) | 31" })
  public void aFunctionKeepsTheValuesOfItsVariables(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** What is written beside an inline function refers to the same variables as without it. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "let $v := 1 return ($v, count(function() {1})) | 1 1",
      "let $v := 1 return (count(function() {1}), $v) | 1 1", "let $v := 1 return (count(function() {$v}), $v) | 1 1",
      "for $v in (2,1) order by $v return ($v, (function($x) {$x + $v})(1)) | 1 2 2 3",
      "let $x := 1 let $f := function($x) {$x} return ($f(3), $x) | 3 1",
      "let $x := 1 let $x := 2 let $f := function() {$x} let $x := 3 return ($f(), $x) | 2 3",
      "(function($x) {$x})(1), $x | err:XPST0008",
      "let $f := function($x) {let $y := $x return $y} return $y | err:XPST0008",
      "copy $c := <a><b/></a> modify insert node (function($n) {<c n='{$n}'/>})(1) into $c return $c/c/@n/string() | 1",
      "let $f := function($x) { delete json $x.a } return $f({'a': 1}) | err:XUST0001" })
  public void variablesBesideAFunction(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
