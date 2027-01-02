package io.brackit.query.expr;

import java.io.PrintWriter;
import java.io.StringWriter;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** NaN and negative zero through every consumer of a numeric comparison. */
public class NumericComparisonTest {
  private static final String NAN = "xs:double('NaN')";

  private static String run(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query(query).serialize(new BrackitQueryContext(), writer);
    writer.flush();
    return out.toString();
  }

  /** F&O 3.1 §4.3: every operator but {@code ne} is false if an operand is NaN. */
  @ParameterizedTest
  @ValueSource(strings = { "eq", "lt", "le", "gt", "ge", "=", "<", "<=", ">", ">=" })
  public void nanSatisfiesNoOperatorButNe(String operator) {
    for (String other : new String[] { "1", "1.5", "1.5e0", "xs:float('2')", NAN, "xs:float('NaN')" }) {
      assertEquals("false", run(NAN + " " + operator + " " + other), other);
      assertEquals("false", run(other + " " + operator + " " + NAN), other);
      // constant operands that the optimizer evaluates
      assertEquals("false", run("(0e0 div 0e0) " + operator + " " + other), other);
    }
    assertEquals("true", run(NAN + " ne " + NAN));
  }

  /** A join is an optimization of the filtered product and must keep the result of the comparison. */
  @ParameterizedTest
  @ValueSource(strings = { "eq", "lt", "le", "gt", "ge", "=", "<", "<=", ">", ">=" })
  public void joinAgreesWithTheComparison(String operator) {
    String keys = "(" + NAN + ", xs:float('NaN'), xs:double('-0'), 0e0, 0, 0.0, 1, 2.5e0)";
    String joined = "for $a in " + keys + " for $b in " + keys + " where $a " + operator
        + " $b return concat($a, '|', $b)";
    String product = "for $a in " + keys + " for $b in " + keys + " return if ($a " + operator
        + " $b) then concat($a, '|', $b) else ()";
    assertEquals(run(product), run(joined));
  }

  /** XQuery 3.1 B.1: an xs:integer operand is promoted to xs:float, not to xs:double, if the other is one. */
  @Test
  public void integerIsPromotedToFloat() {
    for (String integer : new String[] { "16777217", "xs:integer('9007199791611905')" }) {
      String asFloat = "xs:float(" + integer + ")";
      assertEquals("true", run(integer + " eq " + asFloat), integer);
      assertEquals("false", run(integer + " gt " + asFloat), integer);
      assertEquals("1", run("index-of(" + integer + ", " + asFloat + ")"), integer);
    }
  }

  /** F&O 3.1 §14.2.1 fn:distinct-values: NaN equals itself there, and the two zeros are equal. */
  @Test
  public void distinctValues() {
    assertEquals("1", run("count(distinct-values((xs:double('-0'), 0e0, 0, 0.0, xs:float('-0'))))"));
    assertEquals("1", run("count(distinct-values((" + NAN + ", " + NAN + ", xs:float('NaN'))))"));
  }

  /** F&O 3.1 §14.2.2 fn:index-of uses {@code eq}; §14.2.3 fn:deep-equal treats NaN as equal to itself. */
  @Test
  public void indexOfAndDeepEqual() {
    assertEquals("2", run("index-of((" + NAN + ", xs:double('-0')), 0)"));
    assertEquals("", run("index-of((" + NAN + "), " + NAN + ")"));
    assertEquals("true", run("deep-equal(" + NAN + ", " + NAN + ")"));
    assertEquals("true", run("deep-equal(xs:double('-0'), 0)"));
  }

  /** XQuery 3.1 §3.15: a switch compares with fn:deep-equal. */
  @Test
  public void switchOnNan() {
    assertEquals("nan",
                 run("switch (" + NAN + ") case 1 return 'one' case " + NAN + " return 'nan' default return 'none'"));
  }
}
