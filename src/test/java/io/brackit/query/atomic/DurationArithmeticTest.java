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
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/** F&amp;O 3.1 §8.4 and §9.7, and XQuery 3.1 appendix B.2: the operators on durations, dates and times. */
public class DurationArithmeticTest {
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
  @CsvSource(delimiter = '|', value = { "xs:dayTimeDuration('P1D') * 0.5 | PT12H",
      "xs:dayTimeDuration('P1D') div 2 | PT12H", "xs:dayTimeDuration('P3D') * 1.5 | P4DT12H",
      "xs:dayTimeDuration('PT1H') * 0.25 | PT15M", "xs:dayTimeDuration('PT2H10M') * 2.1 | PT4H33M",
      "xs:dayTimeDuration('P1DT2H30M10.5S') div 1.5 | PT17H40M7S", "xs:dayTimeDuration('PT1S') div 3 | PT0.333333S",
      "xs:dayTimeDuration('-P1D') div 2 | -PT12H", "xs:dayTimeDuration('P1D') * -0.5 | -PT12H",
      "xs:dayTimeDuration('P1D') * 0 | PT0S", "xs:dayTimeDuration('-P1D') * 0 | PT0S",
      "xs:dayTimeDuration('P1D') div xs:double('-INF') | PT0S", "0.5 * xs:dayTimeDuration('P1D') | PT12H",
      "2 * xs:yearMonthDuration('P1M') | P2M", "<a>2</a> * xs:dayTimeDuration('P1D') | P2D",
      "2 * xs:duration('P1D') | err:XPTY0004", "2 div xs:dayTimeDuration('P1D') | err:XPTY0004",
      "2 + xs:dayTimeDuration('P1D') | err:XPTY0004",
      "fn:avg((xs:dayTimeDuration('P1D'), xs:dayTimeDuration('P2D'))) | P1DT12H",
      "xs:dayTimeDuration('P1D') * xs:double('NaN') | err:FOCA0005",
      "xs:dayTimeDuration('P1D') div xs:double('NaN') | err:FOCA0005",
      "xs:dayTimeDuration('P1D') * xs:double('INF') | err:FODT0002", "xs:dayTimeDuration('P1D') div 0 | err:FODT0002",
      "xs:dayTimeDuration('PT0S') div 0 | err:FODT0002",
      "xs:yearMonthDuration('P1Y') * xs:double('NaN') | err:FOCA0005" })
  public void scaledDurations(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @ValueSource(strings = { "PT0S", "P99999D", "-P99999D", "P100000D", "-P100000D", "P100000000D",
      "-P100000000D", "P2147483647DT23H59M59.999999S", "-P2147483647DT23H59M59.999999S" })
  public void divisionByEitherInfinityIsZero(String duration) {
    for (String divisor : new String[] { "INF", "-INF" }) {
      assertEquals("PT0S", new DTD(duration).divide(new Dbl(divisor)).stringValue());
      assertEquals("PT0S", run("xs:dayTimeDuration('" + duration + "') div xs:double('" + divisor + "')"));
    }
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "xs:dayTimeDuration('-P1D') div xs:dayTimeDuration('P1D') | -1",
      "xs:dayTimeDuration('P1D') div xs:dayTimeDuration('-PT1H') | -24",
      "xs:dayTimeDuration('-P1D') div xs:dayTimeDuration('-PT1H') | 24",
      "xs:dayTimeDuration('P2147483647D') div xs:dayTimeDuration('P1D') | 2147483647",
      "xs:dayTimeDuration('P2147483647D') div xs:dayTimeDuration('PT0.000001S') | 185542587100800000000",
      "xs:dayTimeDuration('P1D') div xs:dayTimeDuration('PT0S') | err:FOAR0001",
      "xs:yearMonthDuration('-P1Y') div xs:yearMonthDuration('P1M') | -12",
      "xs:yearMonthDuration('P1Y') div xs:yearMonthDuration('-P5M') | -2.4" })
  public void quotientsOfDurations(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "xs:dayTimeDuration('P200000000D') + xs:dayTimeDuration('P1D') | P200000001D",
      "xs:dayTimeDuration('PT1S') - xs:dayTimeDuration('P200000000D') | -P199999999DT23H59M59S",
      "xs:dayTimeDuration('-P2147483647D') - xs:dayTimeDuration('PT23H') | -P2147483647DT23H",
      "xs:dayTimeDuration('P2147483647D') + xs:dayTimeDuration('P1D') | err:FODT0002",
      "fn:sum((xs:dayTimeDuration('P2147483647D'), xs:dayTimeDuration('P1D'))) | err:FODT0002",
      "xs:dayTimeDuration('-P200000000DT1S') * 2 | -P400000000DT2S",
      "xs:dayTimeDuration('P200000DT0.000001S') * 1 | P200000DT0.000001S",
      "xs:dayTimeDuration('P200000DT0.000001S') div 1 | P200000DT0.000001S",
      "xs:dayTimeDuration('P200000DT0.000001S') div 2 | P100000DT0.000001S",
      "xs:dayTimeDuration('P1D') * -2147483647.5 | -P2147483647DT12H",
      "xs:dayTimeDuration('P1D') * 2147483648 | err:FODT0002", "xs:dayTimeDuration('P1D') * -1e300 | err:FODT0002",
      "xs:dayTimeDuration('P1D') div 1e-300 | err:FODT0002", "xs:dayTimeDuration('P1D') * 1e-300 | PT0S",
      "xs:dayTimeDuration('P200000D') div 200000e6 | PT0.0864S", "xs:yearMonthDuration('P1Y') * -1e300 | err:FODT0002",
      "xs:yearMonthDuration('P1Y') * 1e300 | err:FODT0002",
      "xs:dayTimeDuration('PT0.000003S') * 3002399751580331e0 | P104249DT23H47M34.740993S" })
  public void longDurations(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "xs:dayTimeDuration('P1D') + xs:date('2020-01-01') | 2020-01-02",
      "xs:yearMonthDuration('P1Y') + xs:date('2020-01-01') | 2021-01-01",
      "xs:dayTimeDuration('P1D') + xs:dateTime('2020-01-01T00:00:00') | 2020-01-02T00:00:00",
      "xs:dayTimeDuration('PT1H') + xs:time('02:00:00') | 03:00:00",
      "xs:yearMonthDuration('P1M') + xs:time('02:00:00') | err:XPTY0004",
      "xs:dayTimeDuration('P1D') - xs:date('2020-01-01') | err:XPTY0004",
      "xs:date('2020-01-02') - xs:date('2020-01-01') | P1D",
      "xs:date('2020-01-01') + xs:date('2020-01-02') | err:XPTY0004",
      "xs:date('2020-01-01') * xs:date('2020-01-02') | err:XPTY0004",
      "xs:time('01:00:00') div xs:time('02:00:00') | err:XPTY0004",
      "xs:dateTime('2020-01-01T00:00:00') + xs:dateTime('2020-01-01T00:00:00') | err:XPTY0004",
      "xs:time('10:00:00') - 1 | err:XPTY0004", "xs:time('10:00:00') - xs:date('2020-01-01') | err:XPTY0004",
      "xs:date('2020-01-01') - 1 | err:XPTY0004" })
  public void datesAndTimes(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "string(xs:dayTimeDuration('-PT0S')) | PT0S",
      "string(xs:yearMonthDuration('-P0M')) | P0M", "string(xs:dayTimeDuration(xs:yearMonthDuration('-P1M'))) | PT0S",
      "string(xs:duration('-PT0S')) | PT0S" })
  public void zeroHasNoSign(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** The sum, product and quotient agree with exact arithmetic on microseconds. */
  @Test
  public void arithmeticAgreesWithExactArithmetic() {
    Random random = new Random(5);
    for (int i = 0; i < 20_000; i++) {
      int scale = 1 << random.nextInt(20);
      long a = random.nextLong(-1_000_000_000L * scale, 1_000_000_000L * scale);
      long b = random.nextLong(-1_000_000_000L * scale, 1_000_000_000L * scale);
      double factor = random.nextInt(-64, 64) / 8.0;
      assertEquals(duration(a + b), duration(a).add(duration(b)));
      assertEquals(duration(a - b), duration(a).subtract(duration(b)));
      assertEquals(duration(Math.round(a * factor)), duration(a).multiply(new Dbl(factor)), a + " * " + factor);
      if (factor != 0) {
        assertEquals(duration(Math.round(a / factor)), duration(a).divide(new Dbl(factor)), a + " div " + factor);
      }
    }
  }

  private static DTD duration(long micros) {
    long magnitude = Math.abs(micros);
    long day = 86_400_000_000L;
    String seconds = BigDecimal.valueOf(magnitude % day, 6).toPlainString();
    return new DTD((micros < 0 ? "-P" : "P") + magnitude / day + "DT" + seconds + "S");
  }
}
