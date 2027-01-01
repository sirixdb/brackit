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
package io.brackit.query.atomic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/** F&amp;O 3.1 §4.4.5: <code>fn:round-half-to-even</code> rounds the decimal value of a number to a precision. */
public class RoundHalfToEvenTest {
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
  @CsvSource(delimiter = '|', value = { "fn:round-half-to-even(2.5, 2147483647) | 2.5",
      "fn:round-half-to-even(2.5, 2147483648) | 2.5", "fn:round-half-to-even(2.5, 99999999999999999999) | 2.5",
      "fn:round-half-to-even(2.5, -2147483648) | 0", "fn:round-half-to-even(2.5, -99999999999999999999) | 0",
      "fn:round-half-to-even(2.5e0, 99999999999999999999) | 2.5", "fn:round-half-to-even(2.5e0, 400) | 2.5",
      "fn:round-half-to-even(2.5e0, -400) | 0", "fn:round-half-to-even(-2.5e0, -400) | -0",
      "fn:round-half-to-even(xs:float('2.5'), 99999999999999999999) | 2.5",
      "fn:round-half-to-even(25, 4294967295) | 25", "fn:round-half-to-even(25, -40) | 0",
      "fn:round-half-to-even(25, -4294967297) | 0", "fn:round-half-to-even(xs:double('INF'), -3) | INF",
      "fn:round-half-to-even(xs:double('NaN'), 3) | NaN", "fn:round-half-to-even(9.5, -1) | 10",
      "fn:round-half-to-even(9.5, -2) | 0", "fn:round-half-to-even(51, -2) | 100", "fn:round-half-to-even(50, -2) | 0",
      "fn:round-half-to-even(-51, -2) | -100", "fn:round-half-to-even(7, -2) | 0",
      "fn:round-half-to-even(75, -2) | 100", "fn:round-half-to-even(0.75, 0) | 1" })
  public void precisionsBeyondTheDigits(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "fn:round-half-to-even(25, -1) | 20", "fn:round-half-to-even(35, -1) | 40",
      "fn:round-half-to-even(-2147483648, -1) | -2147483650", "fn:round-half-to-even(2147483647, -1) | 2147483650",
      "fn:round-half-to-even(9223372036854775807, -1) | 9223372036854775810",
      "fn:round-half-to-even(99999999999999999999999, -2) | 100000000000000000000000",
      "fn:round-half-to-even(150, -2) | 200", "fn:round-half-to-even(250, -2) | 200",
      "fn:round-half-to-even(250, 2) | 250", "fn:round-half-to-even(250, 0) | 250" })
  public void integersAreRoundedBeforeTheDecimalPoint(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "fn:round-half-to-even(1.15e0, 1) | 1.1",
      "fn:round-half-to-even(xs:float('1.15'), 1) | 1.1", "fn:round-half-to-even(2.5, 0) | 2",
      "fn:round-half-to-even(-4.5e0) | -4", "fn:round-half-to-even(-0.4e0, 0) | -0",
      "fn:round-half-to-even(3.567812e+3, 2) | 3567.81", "fn:round-half-to-even(4.7564e-3, 2) | 0",
      "fn:round-half-to-even(35612.25, -2) | 35600", "fn:round-half-to-even(1e300, 2) | 1.0E300" })
  public void numbersNearToTheMiddle(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @Test
  public void randomNumbersAreRoundedExactly() {
    final Random random = new Random(11);
    for (int i = 0; i < 50_000; i++) {
      final int precision = random.nextInt(-12, 30);
      final double value = switch (random.nextInt(4)) {
        case 0 -> (random.nextInt(2_000_001) - 1_000_000) / Math.pow(10, random.nextInt(8));
        case 1 -> (random.nextInt(20_001) - 10_000 + 0.5) / Math.pow(10, random.nextInt(8));
        case 2 -> (random.nextInt(2_000_001) - 1_000_000) / Math.pow(10, Math.max(precision, 0) + random.nextInt(3));
        default -> (random.nextDouble() - 0.5) * Math.pow(2, random.nextInt(-10, 80));
      };
      final BigDecimal expected = new BigDecimal(value).setScale(precision, RoundingMode.HALF_EVEN);
      final String message = value + " to " + precision;
      assertEquals(expected.doubleValue(), 0.0 + new Dbl(value).roundHalfToEven(precision).doubleValue(), message);
      assertEquals(new BigDecimal((float) value).setScale(precision, RoundingMode.HALF_EVEN).floatValue(),
                   0.0f + new Flt((float) value).roundHalfToEven(precision).floatValue(),
                   message);
      assertEquals(0,
                   expected.compareTo(new Dec(new BigDecimal(value)).roundHalfToEven(precision).decimalValue()),
                   message);
      final long integer = (long) value;
      assertEquals(0,
                   new BigDecimal(integer).setScale(precision, RoundingMode.HALF_EVEN)
                                          .compareTo(new Int64(integer).roundHalfToEven(precision).decimalValue()),
                   integer + " to " + precision);
    }
  }
}
