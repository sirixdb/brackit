package io.brackit.query.atomic;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Random;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** XQuery 3.1 §2.4.3: the effective boolean value of a number is false if it is NaN or equal to zero, else true. */
public class EffectiveBooleanValueTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query(query).serialize(new BrackitQueryContext(), writer);
    writer.flush();
    return out.toString();
  }

  private static void assertTruth(boolean expected, String number) {
    assertEquals(expected ? "1" : "2", run("if (" + number + ") then 1 else 2"), number);
    assertEquals(String.valueOf(expected), run("boolean(" + number + ")"), number);
    assertEquals(String.valueOf(!expected), run("not(" + number + ")"), number);
    assertEquals(expected ? "1" : "", run("for $x in 1 where " + number + " return $x"), number);
    assertEquals(String.valueOf(expected), run("some $x in (0, " + number + ") satisfies $x"), number);
    assertEquals(String.valueOf(expected), run("boolean(for $x in " + number + " return $x)"), number);
  }

  @ParameterizedTest
  @ValueSource(strings = { "0.5", "-0.5", "0.000000000000000001", "1.0", "xs:decimal('4294967296')",
      "xs:decimal('18446744073709551616.5')", "1", "-1", "xs:long(4294967296)", "9223372036854775807",
      "xs:integer('18446744073709551616')", "xs:unsignedByte(1)" })
  public void decimalsOtherThanZeroAreTrue(String number) {
    assertTruth(true, number);
  }

  @ParameterizedTest
  @ValueSource(strings = { "0.0", "0.000", "(0.5 - 0.5)", "0", "xs:long(0)", "xs:unsignedByte(0)",
      "(xs:integer('18446744073709551616') - xs:integer('18446744073709551616'))" })
  public void decimalZeroIsFalse(String number) {
    assertTruth(false, number);
  }

  /** The reference is the sign of the number. */
  @Test
  public void decimalsAgreeWithTheirSign() {
    Random random = new Random(20270104);
    for (int run = 0; run < 20000; run++) {
      BigInteger digits = new BigInteger(random.nextInt(80), random);
      BigDecimal number = new BigDecimal(random.nextBoolean() ? digits : digits.negate(), random.nextInt(40) - 10);
      assertEquals(number.signum() != 0, new Dec(number).booleanValue(), number.toString());
      assertEquals(digits.signum() != 0, new Int(new BigDecimal(digits)).booleanValue(), digits.toString());
      assertEquals(digits.longValue() != 0, new Int64(digits.longValue()).booleanValue(), digits.toString());
      assertEquals(digits.intValue() != 0, new Int32(digits.intValue()).booleanValue(), digits.toString());
    }
    assertEquals(false, new Int("0.0").booleanValue());
  }
}
