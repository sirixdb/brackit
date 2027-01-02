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
public class ForBindEmptyTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    return out.toString();
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "for $o in ({'b':1},{'a':2},{'b':3}) for $x in $o.b return $x | 1 3",
      "for $o in ({'a':1},{'b':2},{'b':3}) for $x in $o.b return $x | 2 3",
      "for $o in ({'b':[1]},{'a':2},{'b':[3]}) for $x in $o.b[] return $x | 1 3",
      "for $o in ({'b':1},{'a':2},{'b':3}) for $x at $p in $o.b return $p | 1 1",
      "for $o in ({'b':1},{'a':2},{'b':3}) for $x in $o.b return 7 | 7 7",
      "for $o in ({'b':1},{'a':2},{'b':3}) let $y := $o.b for $x in $y return $x | 1 3",
      "for $o in ({'b':1},{'a':2},{'b':3}) for $x allowing empty at $p in $o.b return $p | 1 0 1",
      "count(for $i in 1 to 9 for $x in {'a':$i}.b return $x) | 0" })
  public void theLoopGoesOnAfterAnEmptyBinding(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
