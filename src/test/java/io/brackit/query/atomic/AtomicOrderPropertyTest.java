package io.brackit.query.atomic;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.BiFunction;

import io.brackit.query.util.Cmp;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Invariant: the comparison of any two values of one type agrees with the reference order of that
 * type. The reference is computed from the values the atomics were built from, never from the
 * atomics. Every operator of XQuery 3.1 §3.7.1 is checked, as is the total order that grouping,
 * joins and {@code compareTo} use.
 */
public class AtomicOrderPropertyTest {
  private static final long SEED = 20270101L;

  private record Sample<T>(T reference, Atomic atomic) {
  }

  private static boolean holds(Cmp cmp, int order) {
    return switch (cmp) {
      case eq -> order == 0;
      case ne -> order != 0;
      case lt -> order < 0;
      case le -> order <= 0;
      case gt -> order > 0;
      case ge -> order >= 0;
    };
  }

  private static <T> void assertOrder(List<Sample<T>> samples, Comparator<T> reference) {
    for (Sample<T> left : samples) {
      for (Sample<T> right : samples) {
        int order = reference.compare(left.reference(), right.reference());
        for (Cmp cmp : Cmp.values()) {
          assertEquals(holds(cmp, order),
                       cmp.vCmp(null, left.atomic(), right.atomic()),
                       () -> left.atomic() + " " + cmp + " " + right.atomic() + ", seed " + SEED);
        }
        assertEquals(Integer.signum(order),
                     Integer.signum(left.atomic().atomicCmp(right.atomic())),
                     () -> "total order of " + left.atomic() + " and " + right.atomic() + ", seed " + SEED);
      }
    }
  }

  private static <T> List<Sample<T>> samples(Random random, int count, BiFunction<Random, Integer, Sample<T>> next) {
    List<Sample<T>> samples = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      samples.add(next.apply(random, i));
    }
    return samples;
  }

  /** F&O 3.1 §7.2. */
  @Test
  public void booleans() {
    assertOrder(samples(new Random(SEED), 4, (r, i) -> new Sample<>(i % 2 == 1, new Bool(i % 2 == 1))),
                Comparator.<Boolean>naturalOrder());
  }

  /** F&O 3.1 §8.2.1, §8.2.2 and §8.2.5: the order of the signed number of months. */
  @Test
  public void yearMonthDurations() {
    assertOrder(samples(new Random(SEED), 120, (r, i) -> {
      boolean negative = r.nextBoolean();
      int months = i < 4 ? i / 2 : r.nextInt(i < 60 ? 30 : 30_000);
      long reference = negative ? -months : months;
      return new Sample<>(reference, new YMD((negative ? "-P" : "P") + months / 12 + "Y" + months % 12 + "M"));
    }), Comparator.<Long>naturalOrder());
  }

  /** F&O 3.1 §8.2.3, §8.2.4 and §8.2.5: the order of the signed length in time. */
  @Test
  public void dayTimeDurations() {
    assertOrder(samples(new Random(SEED), 200, (r, i) -> {
      boolean negative = r.nextBoolean();
      // small component ranges make durations that differ in one component only likely
      int range = i < 120 ? 2 : Integer.MAX_VALUE;
      long days = i < 4 ? 0 : r.nextInt(range);
      int hours = i < 4 ? 0 : r.nextInt(Math.min(24, range));
      int minutes = i < 4 ? 0 : r.nextInt(Math.min(60, range));
      int micros = i < 4 ? 0 : r.nextInt(Math.min(60_000_000, range));
      BigInteger length = BigInteger.valueOf((days * 24 + hours) * 60 + minutes)
                                    .multiply(BigInteger.valueOf(60_000_000))
                                    .add(BigInteger.valueOf(micros));
      return new Sample<>(negative ? length.negate() : length,
                          new DTD(negative, (int) days, (byte) hours, (byte) minutes, micros));
    }), Comparator.<BigInteger>naturalOrder());
  }

  /**
   * F&O 3.1 §8.2.5 op:duration-equal: xs:duration has no order, only equality; two durations are
   * equal if both their signed months and their signed seconds are equal.
   */
  @Test
  public void durationsAreEqualByMonthsAndSeconds() {
    String[] lexical = { "P0M", "-P0M", "P1Y", "-P1Y", "P12M", "P1D", "-P1D", "PT24H", "P1YT1S", "-P1YT1S", "PT1M",
        "-PT60S", "PT0.5S" };
    long[][] reference = { { 0, 0 }, { 0, 0 }, { 12, 0 }, { -12, 0 }, { 12, 0 }, { 0, 86_400_000 }, { 0, -86_400_000 },
        { 0, 86_400_000 }, { 12, 1000 }, { -12, -1000 }, { 0, 60_000 }, { 0, -60_000 }, { 0, 500 } };
    for (int l = 0; l < lexical.length; l++) {
      for (int r = 0; r < lexical.length; r++) {
        boolean equal = reference[l][0] == reference[r][0] && reference[l][1] == reference[r][1];
        Atomic left = new Dur(lexical[l]);
        Atomic right = new Dur(lexical[r]);
        String pair = lexical[l] + " and " + lexical[r];
        assertEquals(equal, Cmp.eq.vCmp(null, left, right), pair);
        assertEquals(!equal, Cmp.ne.vCmp(null, left, right), pair);
        assertEquals(equal, left.atomicCmp(right) == 0, pair);
        assertEquals(Integer.signum(left.atomicCmp(right)), -Integer.signum(right.atomicCmp(left)), pair);
      }
    }
  }
}
