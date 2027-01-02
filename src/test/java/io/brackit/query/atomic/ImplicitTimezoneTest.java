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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;

/**
 * F&O 3.1 §9.4: a date or time without a timezone is compared as if it had the implicit timezone. The specification
 * leaves the value to the implementation; here it is always UTC.
 */
public class ImplicitTimezoneTest {
  private static final String[] ZONES = { "", "", "Z", "+01:00", "-01:00", "+00:30", "-00:30", "+14:00", "-14:00",
      "+05:45" };

  private static final List<Function<Random, Atomic>> TYPES = List.of(r -> new DateTime(date(r) + "T" + time(r) + zone(
                                                                                                                       r)),
                                                                      r -> new Date(date(r) + zone(r)),
                                                                      r -> new Time(time(r) + zone(r)),
                                                                      r -> new GYE(pick(r, "2019", "2020", "-0001")
                                                                          + zone(r)),
                                                                      r -> new GYM(pick(r,
                                                                                        "2019-12",
                                                                                        "2020-01",
                                                                                        "2020-02",
                                                                                        "-0001-12") + zone(r)),
                                                                      r -> new GMD(pick(r,
                                                                                        "--01-01",
                                                                                        "--02-28",
                                                                                        "--02-29",
                                                                                        "--03-01",
                                                                                        "--12-31") + zone(r)),
                                                                      r -> new GMon(pick(r, "--01", "--02", "--12")
                                                                          + zone(r)),
                                                                      r -> new GDay(pick(r, "---01", "---02", "---31")
                                                                          + zone(r)));

  private static String pick(Random random, String... values) {
    return values[random.nextInt(values.length)];
  }

  private static String zone(Random random) {
    return pick(random, ZONES);
  }

  private static String date(Random random) {
    return pick(random, "2020-01-01", "2019-12-31", "2020-02-29", "2020-03-01", "0001-01-01", "-0001-12-31");
  }

  private static String time(Random random) {
    return pick(random, "00:00:00", "23:00:00", "00:30:00", "01:00:00", "14:00:00", "10:00:00", "00:00:00.5");
  }

  /** The comparison of a type is one total order, with and without timezones, and equal values have one hash. */
  @Test
  public void comparisonIsATotalOrder() {
    Random random = new Random(20270101);
    for (Function<Random, Atomic> type : TYPES) {
      int mixedEqual = 0;
      for (int i = 0; i < 40000; i++) {
        Atomic a = type.apply(random);
        Atomic b = type.apply(random);
        Atomic c = type.apply(random);
        int ab = Integer.signum(a.atomicCmp(b));
        assertEquals(-ab, Integer.signum(b.atomicCmp(a)), a + " " + b);
        assertEquals(ab == 0, a.equals(b), a + " " + b);
        assertEquals(ab == 0, a.eq(b), a + " " + b);
        if (ab == 0) {
          assertEquals(a.hashCode(), b.hashCode(), a + " " + b);
          assertEquals(Integer.signum(a.atomicCmp(c)), Integer.signum(b.atomicCmp(c)), a + " " + b + " " + c);
          mixedEqual += hasZone(a) != hasZone(b) ? 1 : 0;
        } else if (ab == Integer.signum(b.atomicCmp(c))) {
          assertEquals(ab, Integer.signum(a.atomicCmp(c)), a + " " + b + " " + c);
        }
      }
      assertTrue(mixedEqual > 50, type.apply(random).type() + ": " + mixedEqual);
    }
  }

  /** A value without a timezone takes the place of the same value in UTC, whatever it is compared with. */
  @Test
  public void withoutATimezoneIsUtc() {
    for (int i = 0; i < TYPES.size(); i++) {
      for (int seed = 0; seed < 3000; seed++) {
        Atomic value = TYPES.get(i).apply(new Random(seed));
        Atomic other = TYPES.get(i).apply(new Random(seed * 31L + 7));
        if (!hasZone(value)) {
          Atomic utc = (Atomic) new Query(value.type() + "('" + value.stringValue() + "Z')").execute(
                                                                                                     new BrackitQueryContext());
          assertEquals(0, value.atomicCmp(utc), value.toString());
          assertEquals(utc.hashCode(), value.hashCode(), value.toString());
          assertEquals(Integer.signum(utc.atomicCmp(other)),
                       Integer.signum(value.atomicCmp(other)),
                       value + " " + other);
        }
      }
    }
  }

  /** F&O 3.1 §9.7.2 to §9.7.4: the difference of the points in time, whatever timezones the values are written with. */
  @ParameterizedTest
  @CsvSource({ "xs:date('0001-01-01Z'), xs:date('-0001-12-31Z'), P1D",
      "xs:time('08:00:00+09:00'), xs:time('17:00:00-06:00'), -P1D",
      "xs:time('11:12:00Z'), xs:time('04:00:00Z'), PT7H12M",
      "xs:time('11:00:00-05:00'), xs:time('21:30:00+05:30'), PT0S",
      "xs:time('24:00:00'), xs:time('23:59:59'), -PT23H59M59S", "xs:time('12:00:00'), xs:time('12:00:00+00:30'), PT30M",
      "xs:date('2000-10-15-05:00'), xs:date('2000-10-10+02:00'), P5DT7H",
      "xs:date('2000-10-30'), xs:date('1999-11-28'), P337D", "xs:date('2000-10-30'), xs:date('1999-11-28Z'), P337D",
      "xs:date('2020-01-01'), xs:date('2020-01-01+01:00'), PT1H",
      "xs:date('2020-01-01+01:00'), xs:date('2020-01-01'), -PT1H",
      "xs:dateTime('2000-10-30T06:12:00-05:00'), xs:dateTime('1999-11-28T09:00:00Z'), P337DT2H12M",
      "xs:dateTime('2020-03-01T00:00:00'), xs:dateTime('2020-02-28T23:59:59.5Z'), P1DT0.5S" })
  public void differences(String left, String right, String expected) {
    assertEquals(expected, new Query(left + " - " + right).execute(new BrackitQueryContext()).toString());
  }

  /** a - b added to b is a, and b - a is the same length with the other sign. */
  @Test
  public void aDifferenceLeadsBack() {
    Random random = new Random(20270102);
    for (int i = 0; i < 20000; i++) {
      DateTime a = new DateTime(date(random) + "T" + time(random) + zone(random));
      DateTime b = new DateTime(date(random) + "T" + time(random) + zone(random));
      if (a.getYear() > 1 && b.getYear() > 1) {
        DTD difference = a.subtract(b);
        assertEquals(a, b.add(difference), a + " - " + b);
        assertEquals(difference, new DTD("PT0S").subtract(b.subtract(a)), a + " - " + b);
      }
    }
  }

  private static boolean hasZone(Atomic value) {
    return ((AbstractTimeInstant) value).getTimezone() != null;
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "xs:dateTime('2020-01-01T00:00:00') eq xs:dateTime('2020-01-01T00:00:00Z') | true",
      "xs:dateTime('2020-01-01T00:00:00') eq xs:dateTime('2020-01-01T01:00:00+01:00') | true",
      "xs:dateTime('2020-01-01T00:00:00') lt xs:dateTime('2020-01-01T00:00:00.5Z') | true",
      "xs:date('2020-01-01') eq xs:date('2020-01-01Z') | true",
      "xs:date('2020-01-01') lt xs:date('2020-01-01Z') | false",
      "xs:date('2020-01-01') gt xs:date('2020-01-01+01:00') | true",
      "xs:date('2020-01-01') lt xs:date('2020-01-01-01:00') | true",
      "xs:time('12:00:00') eq xs:time('13:00:00+01:00') | true", "xs:time('24:00:00') eq xs:time('00:00:00Z') | true",
      "xs:time('24:00:00') eq xs:time('00:00:00') | true", "xs:time('24:00:00') | 00:00:00",
      "xs:time('24:00:00+01:00') lt xs:time('00:00:01+01:00') | true", "hours-from-time(xs:time('24:00:00')) | 0",
      "xs:time('24:00:00') + xs:dayTimeDuration('PT1M') | 00:01:00",
      "'2020-01-01T24:00:01' castable as xs:dateTime | false", "'2020-01-01T24:00:00' castable as xs:dateTime | true",
      "'24:00:01' castable as xs:time | false", "'24:01:00' castable as xs:time | false",
      "xs:time('00:00:00+01:00') eq xs:time('23:00:00') | false", "xs:gYear('2020') eq xs:gYear('2020Z') | true",
      "xs:gYear('2020') eq xs:gYear('2020+01:00') | false",
      "xs:gYearMonth('2020-01') eq xs:gYearMonth('2020-01Z') | true", "xs:gMonth('--01') eq xs:gMonth('--01Z') | true",
      "xs:gMonthDay('--01-28') eq xs:gMonthDay('--01-28Z') | true",
      "xs:gMonthDay('--01-28+05:45') eq xs:gMonthDay('--12-28') | false",
      "xs:gDay('---31') eq xs:gDay('---31Z') | true",
      "deep-equal(xs:date('2020-01-01'), xs:date('2020-01-01Z')) | true",
      "count(distinct-values((xs:date('2020-01-01'), xs:date('2020-01-01Z'), xs:date('2020-01-01+01:00')))) | 2",
      "index-of((xs:time('12:00:00'), xs:time('12:00:00Z')), xs:time('11:00:00-01:00')) | 1 2",
      "for $x in (xs:date('2020-01-02'), xs:date('2020-01-01Z'), xs:date('2020-01-02+14:00'), xs:date('2020-01-02-14:00')) order by $x return $x | 2020-01-01Z 2020-01-02+14:00 2020-01-02 2020-01-02-14:00",
      "for $x in (xs:date('2020-01-02'), xs:date('2020-01-02Z')) let $d := $x group by $d return count($x) | 2",
      "for $a in (xs:date('2020-01-02'), xs:date('2020-01-03Z')) for $b at $p in (xs:date('2020-01-03'), xs:date('2020-01-02Z')) where $a eq $b return $p | 2 1",
      "max((xs:dateTime('2020-01-01T10:00:00'), xs:dateTime('2020-01-01T10:30:00+01:00'))) | 2020-01-01T10:00:00",
      "min((xs:dateTime('2020-01-01T10:00:00'), xs:dateTime('2020-01-01T10:30:00+01:00'))) | 2020-01-01T10:30:00+01:00",
      "max((xs:date('2020-01-01'), xs:date('2020-01-01-01:00'), xs:date('2019-01-01'))) | 2020-01-01-01:00",
      "min((xs:time('12:00:00'), xs:time('12:30:00+01:00'))) | 12:30:00+01:00", "implicit-timezone() | PT0S",
      "timezone-from-dateTime(current-dateTime()) | PT0S",
      "adjust-dateTime-to-timezone(xs:dateTime('2020-01-01T00:00:00')) eq xs:dateTime('2020-01-01T00:00:00') | true" })
  public void queries(String query, String expected) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    assertEquals(expected, out.toString(), query);
  }

  /** The days follow each other in every year that a date can have, also long before our era. */
  /** The hash at the borders of a day, a month and a year, where the timezone changes the day. */
  @ParameterizedTest
  @CsvSource({ "-0001-12-31T23:00:00-01:00, 0001-01-01T00:00:00Z", "0001-01-01T00:30:00+01:00, -0001-12-31T23:30:00Z",
      "-0001-02-29T23:30:00-01:00, -0001-03-01T00:30:00Z", "2020-01-01T23:00:00-01:00, 2020-01-02T00:00:00Z",
      "2020-01-02T00:30:00+01:00, 2020-01-01T23:30:00Z", "2020-01-30T23:30:00-01:00, 2020-01-31T00:30:00Z",
      "2020-01-31T23:30:00-01:00, 2020-02-01T00:30:00Z", "2020-11-30T23:30:00-01:00, 2020-12-01T00:30:00Z",
      "2020-12-31T23:30:00-01:00, 2021-01-01T00:30:00Z", "2020-02-01T00:30:00+01:00, 2020-01-31T23:30:00Z",
      "2020-01-01T00:30:00+01:00, 2019-12-31T23:30:00Z", "2020-01-01T01:00:00+01:00, 2020-01-01T00:00:00Z",
      "2020-02-29T23:30:00-01:00, 2020-03-01T00:30:00Z" })
  public void equalInstantsHaveOneHash(String one, String other) {
    assertEquals(0, new DateTime(one).atomicCmp(new DateTime(other)));
    assertEquals(new DateTime(one).hashCode(), new DateTime(other).hashCode());
  }

  /** F&O 3.1 §14.4.3: every type that has an order has a maximum and a minimum. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "xs:yearMonthDuration | P1Y | P2Y", "xs:dayTimeDuration | P1D | P2D",
      "xs:date | 2020-01-01 | 2020-01-02", "xs:dateTime | 2020-01-01T00:00:00 | 2020-01-01T00:00:01",
      "xs:time | 10:00:00 | 11:00:00", "xs:boolean | false | true", "xs:anyURI | a | b", "xs:string | a | b" })
  public void maximumAndMinimum(String type, String less, String greater) {
    String values = "((" + type + "('" + greater + "'), " + type + "('" + less + "'), " + type + "('" + greater
        + "')))";
    queries("max" + values, greater);
    queries("min" + values, less);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "xs:date('-0001-12-31') + xs:dayTimeDuration('P1D') | 0001-01-01",
      "xs:date('0001-01-01') - xs:dayTimeDuration('P1D') | -0001-12-31",
      "xs:date('-0001-12-31') + xs:yearMonthDuration('P1M') | 0001-01-31",
      "xs:date('0001-01-31') - xs:yearMonthDuration('P1M') | -0001-12-31",
      "xs:date('-0001-02-29') + xs:yearMonthDuration('P1Y') | 0001-02-28",
      "xs:date('0001-02-28') - xs:yearMonthDuration('P1Y') | -0001-02-28",
      "xs:dateTime('-0001-12-31T24:00:00Z') | 0001-01-01T00:00:00Z",
      "xs:date('-0001-03-01') - xs:dayTimeDuration('P1D') | -0001-02-29",
      "xs:date('-0004-03-01') - xs:dayTimeDuration('P1D') | -0004-02-28" })
  public void calendarHasNoYearZero(String query, String expected) {
    queries(query, expected);
  }

  @Test
  public void everyDayIsOneDayAfterTheOther() {
    for (int year = -32767; year < 32767; year++) {
      if (year == 0) {
        continue;
      }
      Date last = new Date((short) year, (byte) 12, (byte) 31, null);
      Date next = new Date((short) (year == -1 ? 1 : year + 1), (byte) 1, (byte) 1, null);
      assertEquals("P1D", next.subtract(last).toString(), last.toString());
      Date february = new Date((short) year, (byte) 2, (byte) 28, null);
      Date march = new Date((short) year, (byte) 3, (byte) 1, null);
      assertEquals(java.time.Year.isLeap(year < 0 ? year + 1 : year) ? "P2D" : "P1D",
                   march.subtract(february).toString(),
                   march.toString());
    }
  }
}
