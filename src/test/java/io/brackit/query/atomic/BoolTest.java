package io.brackit.query.atomic;

import java.io.PrintWriter;
import java.io.StringWriter;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.util.Cmp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Order of xs:boolean: F&O 3.1 §7.2.2 op:boolean-less-than ("true if $arg1 is false and $arg2 is
 * true"), §7.2.3 op:boolean-greater-than and §7.2.1 op:boolean-equal, as mapped to the comparison
 * operators by XQuery 3.1 Appendix B.2. {@code false()} is therefore smaller than {@code true()}.
 */
public class BoolTest {

  private static final boolean[] VALUES = { false, true };

  private static String run(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query(query).serialize(new BrackitQueryContext(), writer);
    writer.flush();
    return out.toString();
  }

  private static boolean expected(Cmp cmp, boolean left, boolean right) {
    int order = Boolean.compare(left, right);
    return switch (cmp) {
      case eq -> order == 0;
      case ne -> order != 0;
      case lt -> order < 0;
      case le -> order <= 0;
      case gt -> order > 0;
      case ge -> order >= 0;
    };
  }

  private static String general(Cmp cmp) {
    return switch (cmp) {
      case eq -> "=";
      case ne -> "!=";
      case lt -> "<";
      case le -> "<=";
      case gt -> ">";
      case ge -> ">=";
    };
  }

  /** XQuery 3.1 §3.7.1 and §3.7.2, constant operands (folded) and bound operands (evaluated). */
  @ParameterizedTest
  @EnumSource(Cmp.class)
  public void everyOperatorFollowsFalseBeforeTrue(Cmp cmp) {
    for (boolean left : VALUES) {
      for (boolean right : VALUES) {
        String expected = Boolean.toString(expected(cmp, left, right));
        for (String operator : new String[] { cmp.name(), general(cmp) }) {
          String constant = "(" + left + "()) " + operator + " (" + right + "())";
          assertEquals(expected, run(constant), constant);
          String bound = "for $l in (" + left + "(), " + left + "()), $r in xs:boolean('" + right + "') return $l "
              + operator + " $r";
          assertEquals(expected + " " + expected, run(bound), bound);
        }
      }
    }
  }

  /** The reported case: the comparison as the condition of a conditional, XQuery 3.1 §3.14. */
  @Test
  public void lessThanAsCondition() {
    assertEquals("T", run("let $f := xs:boolean('0') return if ($f lt (true())) then 'T' else 'F'"));
    assertEquals("F", run("let $f := xs:boolean('1') return if ($f lt (false())) then 'T' else 'F'"));
  }

  /** XQuery 3.1 §3.12.8: {@code order by} uses {@code lt} on the keys. */
  @ParameterizedTest
  @CsvSource({ "ascending, false false true true", "descending, true true false false" })
  public void orderBy(String direction, String expected) {
    assertEquals(expected, run("for $b in (true(), false(), true(), false()) order by $b " + direction + " return $b"));
  }

  /** F&O 3.1 §14.4.3 fn:max and §14.4.4 fn:min accept xs:boolean and use {@code gt} and {@code lt}. */
  @Test
  public void minAndMax() {
    assertEquals("false", run("min((true(), false(), true()))"));
    assertEquals("true", run("max((false(), true(), false()))"));
  }

  /** The total order behind grouping, joins and {@code compareTo} is the same order. */
  @Test
  public void atomicOrderAgreesWithValueOrder() {
    for (boolean left : VALUES) {
      for (boolean right : VALUES) {
        int expected = Boolean.compare(left, right);
        assertEquals(expected, Integer.signum(new Bool(left).cmp(new Bool(right))));
        assertEquals(expected, Integer.signum(new Bool(left).atomicCmp(new Bool(right))));
        assertEquals(expected, Integer.signum(new Bool(left).compareTo(new Bool(right))));
      }
    }
  }
}
