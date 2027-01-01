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
      "for $a in (1,2) order by $a descending return for $b in (1,2) return $a*10+$b | 21 22 11 12" })
  public void clausesSeeTheTuplesOfTheirExpression(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
