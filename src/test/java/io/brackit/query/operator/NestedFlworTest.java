package io.brackit.query.operator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.compiler.CompileChain;

/**
 * XQuery 3.1 §3.12.2: a tuple for which the binding sequence of a for clause is empty is left out, the next ones not.
 */
public class NestedFlworTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    return out.toString();
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "for $a in (2,1) return for $b in (1,2) order by $b return $a*10+$b | 21 22 11 12",
      "for $a in (2,1) return for $b in (1,2) order by $b descending return $a*10+$b | 22 21 12 11",
      "for $a in (2,1) return for $b in (1,2) count $c return $c | 1 2 1 2",
      "for $a in (2,1) return for $b in (1,2) let $g := 1 group by $g return fn:count($b) | 2 2",
      "for $a in (5,6) return for $b in (1,1,2) group by $b return $a | 5 5 6 6",
      "for $a in (5,6) return for $c in (1,2) return for $b in (2,1) order by $b return $a*100+$c*10+$b | 511 512 521 522 611 612 621 622",
      "for $a in (1,2) order by $a descending return for $b in (1,2) return $a*10+$b | 21 22 11 12",
      "for $a in (5,6) return (for $b in (1,1,2) group by $b return fn:count($a)) | 1 1 1 1",
      "for $a in (5,6) return (for $b in (1,1,2) group by $b where $a eq 5 return [$a,$b]) | [5,1] [5,2]",
      "for $a in (5,6) let $x := for $b in (1,1,2) group by $b return $a return fn:count($x) | 2 2",
      "for $a in (5,6) let $x := for $b in (5,5,2) where $b eq $a group by $b return ($b,$a) return fn:count($x) | 2 0",
      "for $a in (4,2,1) let $x := for $b in (1,1,1,'a') group by $b return fn:min($b) return $a | 4 2 1",
      "for $a in (4,2) let $x := for $b in (1,2,1) group by $b return [$a,$b] return ($a,$x) | 4 [4,1] [4,2] 2 [2,1] [2,2]" })
  public void clausesSeeTheTuplesOfTheirExpression(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "for $a in (1,2) let $x := for $b in (1,3) where $b eq $a for $c in (1,5) where $c eq $a return $c return ($a, [$x]) | 1 [1] 2 []",
      "for $a in (1,2) let $x := for $b in (1,3) for $c in (1,5) where $c eq $b and $b eq $a return $c return ($a, [$x]) | 1 [1] 2 []",
      "for $a in (1,0) let $x := for $b in 1 where $a eq 3 for $c in 2 where $a eq $b and $c eq $b return $c return $a | 1 0",
      "for $a in (4,3) let $x := for $b in (1,2) for $c in () return $b return ($a, [$x]) | 4 [] 3 []",
      "for $a in (4,3) let $x := for $b in (1,2,3) for $c in {'b':7}[?$b eq 2].b return ($b,$c) return ($a, [$x]) | 4 [2,7] 3 [2,7]",
      "for $a in (4,3) let $x := for $b in (1,2,3) for $c in (1 to 3)[?$b eq 1] return $c return ($a, [$x]) | 4 [1,2,3] 3 [1,2,3]",
      "for $a in (4,3) let $x := for $b in (1,2) for $c in () return 5 let $y := for $d in (4,5) where $d eq $a return $d return ($a, [$y]) | 4 [4] 3 []",
      "for $a in (2,0) let $x := for $b in 1 let $y := for $c in () return $c return $y return $a | 2 0",
      "for $a in (2,0) let $x := for $b in 1 let $y := for $c in (1,2) where $c eq $a return $c return ($b,$y) return ($a, [$x]) | 2 [1,2] 0 [1]",
      "for $a in (2,1) let $x := for $b in 2 let $d := 2 where $b = $d for $c in 1 where $a < $b or $c = 7 where $c < $b return $c return [$x] | [] [1]",
      "for $a in 1 let $x := for $c at $p in (2,1) for $e in (0,1) where $e < $a for $d in 2 where $p != $d and $p = $d return 5 return [$x] | []",
      "for $a in (0,1) group by $a let $x := for $b in 2 return $a where $x = $a return $a | 0 1",
      "for $a in (2,0) let $x := for $d in 1 for $e in $d let $y := for $f in $a return $f where $a < $y group by $e return $y return ($a, [$x]) | 2 [] 0 []",
      "for $a in 1 let $x := for $b in 1 where $a eq $b let $y := for $c in () return $c return $b return $x | 1",
      "for $a in 1 let $x := let $y := for $b in () return $b return $a return $x | 1",
      "for $a in (1,2) for $b in (1,2) let $x := for $c in (1,2,3) for $d in ($a,$b) where $c = $d return $c return [$x] | [1,1] [1,2] [1,2] [2,2]" })
  public void anEmptyNestedExpressionKeepsTheTupleOnce(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "for $a in (1,1) for $b in (5,6) let $g := 1 group by $g for $c in (1,2) where $g eq $c return (fn:sum($b), fn:count($b), $b) | 22 4 5 6 5 6",
      "for $a in (1,1) for $b in 0 let $g := 1 group by $g return for $c in (1,2) where $a = $c return $b | 0 0",
      "for $a in (1,2,3) let $g := $a mod 2 let $h := 1 group by $g, $h group by $h return fn:count($a) | 3",
      "for $a in (1,2,3) let $g := $a mod 2 let $h := 1 group by $g, $h group by $h return [$a] | [1,3,2]",
      "for $a in (1,2,3) let $g := $a mod 2 let $h := 1 group by $g, $h group by $h return fn:sum($g) | 1",
      "for $a in (1,2,3) let $g := 1 group by $g order by fn:count($a) return [fn:max($a), $a] | [3,1,2,3]",
      "for $a in (1,2) let $x := for $b in (1,2,2) where $b eq $a return $b where fn:count($x) ge 1 for $c in (1,2) where $c eq $a return ($x,';') | 1 ; 2 2 ;",
      "for $a in (1,2) let $x := for $b in (1,2,2) where $b eq $a return $b for $c in (1,2) where $c eq $a return (fn:count($x),';') | 1 ; 2 ;",
      "for $a in (1,2) let $k := 1 let $x := for $b in (1,2,2) where $b = $a return $b let $s := fn:sum($x) group by $k let $t := fn:count($x) group by $t return ($t, fn:count($s)) | 3 2",
      "for $a in (1,2) let $k := 1 let $x := for $b in (1,2,2) where $b = $a return $b group by $k return fn:sum($x) | 5" })
  public void groupedVariablesKeepAllValuesForLaterClauses(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "for $a in (2,1) count $c where $a eq 1 return $c | 2",
      "for $a in (2,1,3) count $c where $a ge 2 return $c | 1 3",
      "for $a in (2,1,3) count $c where $a ge 2 count $d return [$c,$d] | [1,1] [3,2]",
      "for $a in (2,1,3) where $a ge 2 count $c return $c | 1 2",
      "for $a in (2,1,3) count $c for $b in (1,2) where $a eq $b return $c | 1 2",
      "for $a in (1,2,3) let $g := $a mod 2 group by $g where $g eq 1 return [$a] | [1,3]",
      "for $a in (0,1) let $x := 1 count $n for $d in $x where $d eq $n and $d = $a return $d | ''",
      "for $a in (1,0) let $x := 1 count $n for $d in $x where $d eq $n and $d = $a return [$a,$n,$d] | [1,1,1]",
      "for $a in (1,2) let $x := 2 count $n for $d in $x where $d eq $n and $d = $a return [$a,$n,$d] | [2,2,2]" })
  public void countNumbersTheTuplesBeforeALaterWhere(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** The optimizer sorts the variables of an expression by their scope; 32 and more need a real order. */
  @Test
  public void expressionsWithManyVariablesAreSorted() {
    for (String query : new String[] {
        "for $v0 in ( ) for $v1 in ( for $v2 in $v0 let $v3 := for $v4 in ( ) let $v7 := for $v8 in $v0 "
            + "< $v0 where $v8 = $v4 and $v4 = $v0 return $v8 for $v9 in $v4 = $v7 where $v0 = $v4 ( $v7 ) "
            + "return ( $v2 ) let $v10 := for $v11 in ( ) let $v12 := $v11 return ( $v3 ) group by $v3 return "
            + "( ( $v10 ) , $v0 ) ) where $v0 = $v1 return $v0 ",
        "for $v0 in ( ) where $v0 for $v1 at $v2 in ( for $v3 in ( for $v4 in ( ) for $v5 in ( ) where "
            + "$v5 = $v0 or $v5 = $v5 return ( for $v6 in ( ) where $v6 = $v6 for $v7 in ( ) where $v6 = $v5 "
            + "and $v4 = $v7 where $v6 return $v5 ) ) where $v3 = $v0 and $v3 = $v0 let $v8 := ( ) where $v0 < "
            + "$v3 and $v0 = $v8 for $v9 in ( for $v10 in ( $v8 ) where $v8 != $v3 return ( $v0 ) ) where $v8 "
            + "eq $v9 where $v3 return $v9 ) where $v1 = $v0 where $v0 = $v2 return ( ) " }) {
      assertDoesNotThrow(() -> new CompileChain().compile(query), query);
    }
  }
}
