package io.brackit.query.atomic;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.util.Random;
import java.util.regex.Pattern;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.ErrorCode;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * F&O 3.1 §19.1.2, cast of xs:double and xs:float to xs:string: an absolute value from 0.000001 up to,
 * but not including, 1000000 is written like an xs:decimal, any other finite value in the canonical
 * representation of XML Schema, mantissa with one digit before and at least one after the decimal
 * point, then {@code E} and the exponent. Casting the string back gives the same value.
 */
public class FloatingPointPrintTest {
  private static final long SEED = 20270102L;

  private static final Pattern PLAIN = Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]*[1-9])?");

  private static final Pattern CANONICAL = Pattern.compile("-?[1-9]\\.(0|[0-9]*[1-9])E(0|-?[1-9][0-9]*)");

  private static String run(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query(query).serialize(new BrackitQueryContext(), writer);
    writer.flush();
    return out.toString();
  }

  @ParameterizedTest
  @CsvSource({ "1.0e10, 1.0E10", "1.0e20, 1.0E20", "1.5e100, 1.5E100", "1.0e-10, 1.0E-10", "-2.5e-20, -2.5E-20",
      "1e6, 1.0E6", "1234567.5e0, 1.2345675E6", "-1000001e0, -1.000001E6", "9999999e0, 9.999999E6", "1e7, 1.0E7",
      "999999.9e0, 999999.9", "100000e0, 100000", "120e0, 120", "1e0, 1", "0.5e0, 0.5", "-0.25e0, -0.25", "1e-3, 0.001",
      "1.5e-4, 0.00015", "1e-6, 0.000001", "-1.25e-6, -0.00000125", "9.9e-7, 9.9E-7",
      "0.0000012345678901234567e0, 0.0000012345678901234567", "1.7976931348623157e308, 1.7976931348623157E308",
      "4.9e-324, 4.9E-324", "0e0, 0" })
  public void doubles(String literal, String expected) {
    assertEquals(expected, run(literal));
    assertEquals(expected, run("string(xs:double('" + literal + "'))"));
    assertEquals("{\"v\":" + expected + "}", run("{\"v\": " + literal + "}"));
  }

  @ParameterizedTest
  @CsvSource({ "1.0e10, 1.0E10", "1e-20, 1.0E-20", "0.1, 0.1", "16777216, 1.6777216E7", "1234567, 1.234567E6",
      "0.00012345678, 0.00012345678", "3.4028235e38, 3.4028235E38", "1.4e-45, 1.4E-45", "-120, -120",
      // the nearest xs:float is less than 0.000001
      "1e-6, 1.0E-6", "-0, -0", "INF, INF", "-INF, -INF", "NaN, NaN" })
  public void floats(String lexical, String expected) {
    assertEquals(expected, run("xs:float('" + lexical + "')"));
  }

  @Test
  public void specialDoubles() {
    assertEquals("INF -INF NaN -0 0", run("for $s in ('INF', '-INF', 'NaN', '-0', '0') return xs:double($s)"));
  }

  private static void assertForm(double value, String shortest, String printed) {
    double magnitude = Math.abs(value);
    Pattern form = magnitude >= 1e-6 && magnitude < 1e6 ? PLAIN : CANONICAL;
    assertTrue(form.matcher(printed).matches(), () -> printed + " for " + shortest + ", seed " + SEED);
    assertEquals(0, new BigDecimal(shortest).compareTo(new BigDecimal(printed)), () -> printed + " for " + shortest);
  }

  /** Every bit pattern is equally likely, so the sample covers all exponents. */
  @Test
  public void printAndParseOfRandomBitPatterns() {
    Random random = new Random(SEED);
    for (int i = 0; i < 200_000; i++) {
      assertDouble(Double.longBitsToDouble(random.nextLong()));
      assertFloat(Float.intBitsToFloat(random.nextInt()));
    }
  }

  /** Values of everyday magnitude, where both forms and the limits between them occur. */
  @Test
  public void printAndParseNearTheLimits() {
    Random random = new Random(SEED);
    for (int i = 0; i < 200_000; i++) {
      double value = (random.nextBoolean() ? 1 : -1) * (1 + 9 * random.nextDouble()) * Math.pow(10,
                                                                                                random.nextInt(18) - 9);
      assertDouble(value);
      assertFloat((float) value);
      double decimal = BigDecimal.valueOf(random.nextInt(2_000) - 1_000, random.nextInt(20) - 9).doubleValue();
      assertDouble(decimal);
      assertFloat((float) decimal);
    }
    for (int exponent = -30; exponent <= 30; exponent++) {
      double power = Double.parseDouble("1e" + exponent);
      for (double value : new double[] { power, Math.nextUp(power), Math.nextDown(power) }) {
        assertDouble(value);
        assertDouble(-value);
      }
      for (float value : new float[] { (float) power, Math.nextUp((float) power), Math.nextDown((float) power) }) {
        assertFloat(value);
        assertFloat(-value);
      }
    }
  }

  private static void assertDouble(double value) {
    String printed = new Dbl(value).stringValue();
    for (Dbl parsed : new Dbl[] { Dbl.parse(printed), new Dbl(printed) }) {
      assertEquals(Double.doubleToLongBits(value), Double.doubleToLongBits(parsed.doubleValue()), printed);
    }
    if (value != 0 && !Double.isNaN(value) && !Double.isInfinite(value)) {
      assertForm(value, Double.toString(value), printed);
    }
  }

  private static void assertFloat(float value) {
    String printed = new Flt(value).stringValue();
    for (Flt parsed : new Flt[] { Flt.parse(printed), new Flt(printed) }) {
      assertEquals(Float.floatToIntBits(value), Float.floatToIntBits(parsed.floatValue()), printed);
    }
    if (value != 0 && !Float.isNaN(value) && !Float.isInfinite(value)) {
      assertForm(value, Float.toString(value), printed);
    }
  }

  /** F&O 3.1 §19.2: INF, -INF and NaN are in the lexical space of xs:float, other words are not. */
  @Test
  public void specialFloatsFromTheirLexicalForm() {
    assertEquals(Float.POSITIVE_INFINITY, new Flt("INF").floatValue());
    assertEquals(Float.NEGATIVE_INFINITY, new Flt(" -INF ").floatValue());
    assertTrue(Float.isNaN(new Flt("NaN").floatValue()));
    assertEquals(ErrorCode.ERR_INVALID_VALUE_FOR_CAST,
                 assertThrows(QueryException.class, () -> new Flt("x")).getCode());
  }

  /** The decimal form has no exponent, so its trailing zeros never carry a value: §19.1.2, xs:decimal. */
  @ParameterizedTest
  @CsvSource({ "10.0, 10", "100, 100", "0.10, 0.1", "12300.4500, 12300.45", "0.0, 0" })
  public void decimals(String literal, String expected) {
    assertEquals(expected, run(literal));
  }
}
