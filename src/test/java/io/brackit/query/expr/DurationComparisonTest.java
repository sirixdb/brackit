package io.brackit.query.expr;

import java.io.PrintWriter;
import java.io.StringWriter;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Order of negative durations, F&O 3.1 §8.2. */
public class DurationComparisonTest {

  private static String run(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query(query).serialize(new BrackitQueryContext(), writer);
    writer.flush();
    return out.toString();
  }

  @ParameterizedTest
  @CsvSource({ "dayTimeDuration, -P1D, lt, P1D, true", "dayTimeDuration, -P2D, lt, -P1D, true",
      "dayTimeDuration, P1D, gt, -P2D, true", "dayTimeDuration, -PT1H, lt, -PT1M, true",
      "dayTimeDuration, -PT0S, eq, PT0S, true", "dayTimeDuration, -PT0S, lt, PT0S, false",
      "yearMonthDuration, -P2M, lt, -P1M, true", "yearMonthDuration, -P1Y, lt, P1M, true",
      "yearMonthDuration, P1M, le, -P1Y, false", "yearMonthDuration, -P0M, eq, P0M, true" })
  public void negativeDurations(String type, String left, String operator, String right, String expected) {
    String query = "xs:" + type + "('" + left + "') " + operator + " xs:" + type + "('" + right + "')";
    assertEquals(expected, run(query), query);
  }

  /** XQuery 3.1 §3.12.8, F&O 3.1 §14.4.3 and §14.4.4. */
  @Test
  public void orderByAndAggregates() {
    String durations = "(xs:dayTimeDuration('P1D'), xs:dayTimeDuration('-P1D'), xs:dayTimeDuration('-P2D'))";
    assertEquals("-P2D -P1D P1D", run("for $d in " + durations + " order by $d return $d"));
    assertEquals("-P2D", run("min(" + durations + ")"));
    assertEquals("P1D", run("max(" + durations + ")"));
  }
}
