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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/**
 * F&amp;O 3.1 §8.1.1 and §9.1.1: an implementation can limit the years of dates and the length of durations, and has to
 * raise an error beyond the limits.
 */
public class DateTimeLimitsTest {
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
  @CsvSource(delimiter = '|', value = { "xs:date('4294967296-01-01') | err:FORG0001",
      "xs:date('-4294967296-01-01') | err:FORG0001", "xs:dateTime('4294967296-01-01T00:00:00') | err:FORG0001",
      "xs:gYear('4294967296') | err:FORG0001", "xs:gYearMonth('4294967296-01') | err:FORG0001",
      "xs:duration('P4294967296Y') | err:FORG0001", "xs:duration('P4294967296M') | err:FORG0001",
      "xs:duration('P4294967296D') | err:FORG0001", "xs:duration('PT4294967296H') | err:FORG0001",
      "xs:duration('PT4294967296M') | err:FORG0001", "xs:duration('PT4294967296S') | err:FORG0001",
      "xs:duration('P1Y4294967296M') | err:FORG0001", "xs:duration('P1M4294967296D') | err:FORG0001",
      "xs:duration('PT1H4294967296M') | err:FORG0001", "xs:duration('PT1M4294967296S') | err:FORG0001",
      "xs:dayTimeDuration('P4294967296D') | err:FORG0001", "xs:yearMonthDuration('P4294967296Y') | err:FORG0001",
      "xs:yearMonthDuration('P1Y4294967296M') | err:FORG0001", "xs:dayTimeDuration('P2147483647DT24H') | err:FORG0001",
      "xs:dayTimeDuration('P2147483647DT23H60M') | err:FORG0001",
      "xs:dayTimeDuration('P2147483647DT23H59M60S') | err:FORG0001",
      "xs:dayTimeDuration('P2147483647DT2147483647H2147483647M2147483647S') | err:FORG0001",
      "xs:dayTimeDuration('P2147483647DT23H59M59S') | P2147483647DT23H59M59S",
      "'4294967296-01-01' castable as xs:date | false", "xs:dayTimeDuration('PT2147483647S') | P24855DT3H14M7S" })
  public void numbersThatDoNotFit(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "xs:date('2020-01-01') + xs:dayTimeDuration('P2147483647D') | err:FODT0001",
      "xs:date('2020-01-01') - xs:dayTimeDuration('P2147483647D') | err:FODT0001",
      "xs:date('2020-01-01') + xs:yearMonthDuration('P32767Y') | err:FODT0001",
      "xs:date('-2020-01-01') - xs:yearMonthDuration('P32767Y') | err:FODT0001",
      "xs:date('32767-12-31') + xs:dayTimeDuration('P1D') | err:FODT0001",
      "xs:date('32767-12-30') + xs:dayTimeDuration('P1D') | 32767-12-31",
      "xs:date('-32767-01-01') - xs:dayTimeDuration('P1D') | err:FODT0001",
      "xs:date('-32767-01-02') - xs:dayTimeDuration('P1D') | -32767-01-01",
      "xs:dateTime('2020-01-31T23:00:00') + xs:dayTimeDuration('P2147483647DT2H') | err:FODT0001",
      "adjust-dateTime-to-timezone(xs:dateTime('32767-12-31T23:30:00Z'), xs:dayTimeDuration('PT1H')) | err:FODT0001",
      "xs:time('10:00:00') + xs:dayTimeDuration('P2147483647DT1H') | 11:00:00",
      "xs:time('10:00:00') - xs:dayTimeDuration('P2147483647DT11H') | 23:00:00" })
  public void datesBeyondTheLimits(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** XSD 1.1 §3.3.7.2 maps 24:00:00 to the next day; the resulting year must be representable. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "32767-12-31T24:00:00 | err:FORG0001",
      "32767-12-30T24:00:00 | 32767-12-31T00:00:00", "32766-12-31T24:00:00 | 32767-01-01T00:00:00",
      "32767-12-31T23:59:59 | 32767-12-31T23:59:59" })
  public void midnightAtYearLimit(String lexical, String expected) {
    assertEquals(expected, run("xs:dateTime('" + lexical + "')"));
  }

  /** XSD 1.1 §3.3.7.2–§3.3.14.2: every timezone fragment is between -14:00 and +14:00. */
  @ParameterizedTest
  @CsvSource({ "dateTime,2020-01-01T00:00:00", "date,2020-01-01", "time,00:00:00", "gYear,2020", "gYearMonth,2020-01",
      "gMonth,--01", "gMonthDay,--01-01", "gDay,---01" })
  public void timezoneLimits(String type, String lexical) {
    for (String sign : new String[] { "+", "-" }) {
      for (String offset : new String[] { "13:59", "14:00" }) {
        String query = "'" + lexical + sign + offset + "' castable as xs:" + type;
        assertEquals("true", run(query), query);
      }
      for (String offset : new String[] { "14:01", "15:00", "24:00", "13:60", "25:00" }) {
        String query = "xs:" + type + "('" + lexical + sign + offset + "')";
        assertEquals("err:FORG0001", run(query), query);
      }
    }
  }

  /** The calendar of the JDK is the same. */
  @Test
  public void additionAgreesWithTheCalendar() {
    Random random = new Random(7);
    for (int i = 0; i < 2_000; i++) {
      LocalDateTime dateTime = LocalDateTime.of(1 + random.nextInt(4000), 1, 1, 0, 0)
                                            .plusMinutes(random.nextInt(530_000));
      int minutes = random.nextInt(4_000_000) - 2_000_000;
      int months = random.nextInt(2_000) - 1_000;
      if (dateTime.getYear() < 90) {
        continue; // the year before 1 has the number 0 in one of them only
      }
      assertEquals(text(dateTime.plusMinutes(minutes)),
                   run("string(xs:dateTime('" + text(dateTime) + "') + xs:dayTimeDuration('" + (minutes < 0 ? "-" : "")
                       + "PT" + Math.abs(minutes) + "M'))"));
      assertEquals(text(dateTime.plusMonths(months)),
                   run("string(xs:dateTime('" + text(dateTime) + "') + xs:yearMonthDuration('" + (months < 0 ? "-" : "")
                       + "P" + Math.abs(months) + "M'))"));
    }
  }

  private static String text(LocalDateTime dateTime) {
    return dateTime.format(DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss"));
  }
}
