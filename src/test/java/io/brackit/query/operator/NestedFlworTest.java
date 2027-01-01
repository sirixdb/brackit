package io.brackit.query.operator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;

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
      "for $a in (4,3) let $x := for $b in (1,2) for $c in () return 5 let $y := for $d in (4,5) where $d eq $a return $d return ($a, [$y]) | 4 [4] 3 []" })
  public void anEmptyNestedExpressionKeepsTheTupleOnce(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
