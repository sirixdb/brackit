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
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;

/**
 * Durations and points in time as keys: {@link Object#hashCode()} has to agree with {@code equals}, which for these
 * types is {@code eq} (F&amp;O 3.1 §8.2.4 and §9.4). fn:distinct-values (§14.2.1), group by (XQuery 3.1 §3.12.7) and
 * joins depend on it.
 */
public class DateAndDurationHashTest {
  private static final String[] ZONES = { "", "Z", "+00:00", "-00:00", "+01:00", "-01:00", "+00:30", "-00:30", "+14:00",
      "-14:00", "+05:45" };

  @Test
  public void equalDurationsHaveOneHash() {
    List<Atomic> values = new ArrayList<>();
    for (String months : new String[] { "P0M", "-P0M", "P0Y", "P12M", "P1Y", "P13M", "P1Y1M", "-P12M", "-P1Y",
        "P1M" }) {
      values.add(new YMD(months));
      values.add(new Dur(months));
    }
    for (String seconds : new String[] { "PT0S", "-PT0S", "P1D", "PT24H", "PT1440M", "PT86400S", "-P1D", "-PT24H",
        "PT0.5S", "PT0.500S", "PT60S", "PT1M", "-PT60S", "PT3600S", "PT60M", "PT1H" }) {
      values.add(new DTD(seconds));
      values.add(new Dur(seconds));
    }
    values.add(new Dur("P12MT24H"));
    values.add(new Dur("P1Y1D"));
    values.add(new DTD(true, 0, (byte) 0, (byte) 0, 0));
    assertTrue(equalPairs(values) > 50);
  }

  @Test
  public void equalPointsInTimeHaveOneHash() {
    Random random = new Random(20270104);
    List<Function<String, Atomic>> types = List.of(zone -> new DateTime(date(random) + "T" + time(random) + zone),
                                                   zone -> new Date(date(random) + zone),
                                                   zone -> new Time(time(random) + zone),
                                                   zone -> new GYE(year(random) + zone),
                                                   zone -> new GYM(year(random) + "-" + month(random) + zone),
                                                   zone -> new GMD("--" + month(random) + "-" + day(random) + zone),
                                                   zone -> new GMon("--" + month(random) + zone),
                                                   zone -> new GDay("---" + day(random) + zone));
    for (Function<String, Atomic> type : types) {
      List<Atomic> values = new ArrayList<>();
      for (int i = 0; i < 1500; i++) {
        values.add(type.apply(ZONES[random.nextInt(ZONES.length)]));
      }
      assertTrue(equalPairs(values) > 100, values.get(0).type().toString());
    }
  }

  /** Cost: the keys that data has are spread over a hash table, and values next to each other do not collide. */
  @Test
  public void differentValuesHaveDifferentHashes() {
    List<Atomic> times = new ArrayList<>();
    List<Atomic> lengths = new ArrayList<>();
    for (int minute = 0; minute < 24 * 60; minute++) {
      byte hours = (byte) (minute / 60);
      times.add(new DateTime((short) 2020, (byte) 1, (byte) 1, hours, (byte) (minute % 60), 0, null));
      lengths.add(new DTD(false, 0, hours, (byte) (minute % 60), 0));
    }
    assertSpread(times);
    assertSpread(lengths);

    List<Atomic> days = new ArrayList<>();
    for (int year = 2000; year < 2030; year++) {
      for (int month = 1; month <= 12; month++) {
        for (int day = 1; day <= 28; day++) {
          days.add(new Date((short) year, (byte) month, (byte) day, null));
        }
      }
    }
    assertSpread(days);

    List<Atomic> months = new ArrayList<>();
    List<Atomic> dayLengths = new ArrayList<>();
    for (int i = 0; i < 1200; i++) {
      months.add(new YMD(false, (short) (i / 12), (byte) (i % 12)));
      dayLengths.add(new DTD(false, i, (byte) 0, (byte) 0, 0));
    }
    assertSpread(months);
    assertSpread(dayLengths);

    List<Atomic> mixed = new ArrayList<>();
    List<Atomic> seconds = new ArrayList<>();
    List<Atomic> secondLengths = new ArrayList<>();
    for (int i = 0; i < 1200; i++) {
      mixed.add(new Dur(false, (short) (i % 30 / 12), (byte) (i % 30 % 12), i / 30, (byte) 0, (byte) 0, 0));
      seconds.add(new DateTime((short) 2020, (byte) 1, (byte) 1, (byte) 1, (byte) (i / 60), i % 60 * 1_000_000, null));
      secondLengths.add(new DTD(false, 0, (byte) 1, (byte) (i / 60), i % 60 * 1_000_000));
    }
    assertSpread(mixed);
    assertSpread(seconds);
    assertSpread(secondLengths);
  }

  /**
   * The hashes are different, and a table of twice the size that uses their low bits as HashMap does is well filled.
   */
  private static void assertSpread(List<Atomic> values) {
    Set<Integer> hashes = new HashSet<>();
    Set<Integer> buckets = new HashSet<>();
    int mask = (Integer.highestOneBit(values.size()) << 1) - 1;
    for (Atomic value : values) {
      int hash = value.hashCode();
      hashes.add(hash);
      buckets.add((hash ^ hash >>> 16) & mask);
    }
    assertEquals(values.size(), hashes.size(), values.get(1).toString());
    assertTrue(buckets.size() > values.size() / 2, values.get(1) + ": " + buckets.size() + " of " + values.size());
  }

  private static int equalPairs(List<Atomic> values) {
    int pairs = 0;
    for (Atomic left : values) {
      for (Atomic right : values) {
        if (left != right && left.equals(right)) {
          assertEquals(left.hashCode(), right.hashCode(), left + " " + right);
          pairs++;
        }
      }
    }
    return pairs;
  }

  private static String year(Random random) {
    return new String[] { "2019", "2020", "0001", "-0001" }[random.nextInt(4)];
  }

  private static String month(Random random) {
    return new String[] { "01", "02", "12" }[random.nextInt(3)];
  }

  private static String day(Random random) {
    return new String[] { "01", "02", "28" }[random.nextInt(3)];
  }

  private static String date(Random random) {
    return new String[] { "2020-01-01", "2019-12-31", "2020-02-29", "2020-03-01", "0001-01-01", "-0001-12-31" }[random
                                                                                                                      .nextInt(6)];
  }

  private static String time(Random random) {
    return new String[] { "00:00:00", "23:00:00", "23:30:00", "00:30:00", "01:00:00", "00:00:00.5", "24:00:00" }[random
                                                                                                                       .nextInt(7)];
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "distinct-values((xs:duration('P1Y'), xs:yearMonthDuration('P12M'), xs:duration('-P1Y'))) | P1Y -P1Y",
      "distinct-values((xs:dayTimeDuration('PT24H'), xs:dayTimeDuration('P1D'), 1)) | P1D 1",
      "distinct-values((xs:time('12:00:00Z'), xs:time('13:00:00+01:00'))) | 12:00:00Z",
      "distinct-values((xs:date('2020-01-01'), xs:date('2020-01-01'), xs:date('2020-01-02'))) | 2020-01-01 2020-01-02",
      "distinct-values((xs:dateTime('2020-01-01T00:00:00Z'), xs:dateTime('2019-12-31T23:00:00-01:00'))) | 2020-01-01T00:00:00Z",
      "for $a in (xs:duration('P1D'), xs:dayTimeDuration('PT24H')) let $d := $a group by $d return count($a) | 2",
      "for $a in (xs:date('2020-01-01'), xs:date('2020-01-01')) let $d := $a group by $d return count($a) | 2" })
  public void valuesThatAreEqualAreOneKey(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** XQuery 3.1 §3.7.1 and §3.7.2: a join returns what the comparison selects, for each type on either side. */
  @Test
  public void joinsCompareAsTheOperatorDoes() {
    String[] keys = { "xs:duration('P1Y')", "xs:yearMonthDuration('P12M')", "xs:duration('P1D')",
        "xs:dayTimeDuration('PT24H')", "xs:dayTimeDuration('PT0S')", "xs:yearMonthDuration('P0M')",
        "xs:duration('-P1Y')", "xs:yearMonthDuration('-P1Y')" };
    for (String operator : new String[] { "eq", "=" }) {
      for (String left : keys) {
        for (String right : keys) {
          assertEquals(run("if (" + left + " " + operator + " " + right + ") then 1 else ()"),
                       run("for $a in (" + left + ", ()) for $b in (" + right + ", ()) where $a " + operator
                           + " $b return 1"),
                       left + " " + operator + " " + right);
        }
      }
      String all = "(" + String.join(", ", keys) + ")";
      assertEquals("2 2 2 2 2 2 2 2",
                   run("for $a in " + all + " return count(for $c in $a for $b in " + all + " where $c " + operator
                       + " $b return 1)"));
      assertEquals("16",
                   run("count(for $a in " + all + " for $b in " + all + " where $a " + operator + " $b return 1)"));
    }
    assertEquals("1 2",
                 run("for $a in (xs:date('2020-01-01Z'), xs:date('2020-01-02')) for $b at $p in (xs:date('2020-01-01Z'), "
                     + "xs:date('2020-01-02')) where $a eq $b return $p"));
    assertEquals("1 1",
                 run("for $a in (xs:time('12:00:00Z'), xs:time('13:00:00+01:00')) for $b at $p in "
                     + "(xs:time('11:00:00-01:00'), xs:time('12:00:00+01:00')) where $a eq $b return $p"));
  }

  /** An untyped value is compared in the type of the other operand (XQuery 3.1 §3.7.2), not as xs:duration. */
  @Test
  public void untypedKeysOfAJoin() {
    assertEquals("P1Y P12M",
                 run("for $a in (<a>P1Y</a>, <a>P12M</a>) for $b in (xs:yearMonthDuration('P1Y'), "
                     + "xs:yearMonthDuration('P2Y')) where $a = $b return string($a)"));
    assertEquals("P1Y",
                 run("for $a in (xs:yearMonthDuration('P1Y'), xs:yearMonthDuration('P2Y')) for $b in (<a>P12M</a>, "
                     + "<a>P1M</a>) where $a = $b return $a"));
  }

  private static String run(String query) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    return out.toString();
  }
}
