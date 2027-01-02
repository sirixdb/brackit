package io.brackit.query.atomic;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.BiFunction;

import io.brackit.query.util.Cmp;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

  private static final double[] SPECIAL_DOUBLES = { 0.0, -0.0, 1.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY,
      Double.NEGATIVE_INFINITY, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, 0.1 };

  private static boolean ieee(Cmp cmp, double left, double right) {
    return switch (cmp) {
      case eq -> left == right;
      case ne -> left != right;
      case lt -> left < right;
      case le -> left <= right;
      case gt -> left > right;
      case ge -> left >= right;
    };
  }

  /** The total order: numeric order, both zeros equal, NaN equal to itself and above everything. */
  private static int totalOrder(double left, double right) {
    if (Double.isNaN(left) || Double.isNaN(right)) {
      return Boolean.compare(Double.isNaN(left), Double.isNaN(right));
    }
    return left < right ? -1 : left > right ? 1 : 0;
  }

  private static void assertIeee(double left, double right, Atomic leftAtomic, Atomic rightAtomic) {
    String pair = leftAtomic.type() + " " + left + " and " + rightAtomic.type() + " " + right + ", seed " + SEED;
    for (Cmp cmp : Cmp.values()) {
      assertEquals(ieee(cmp, left, right), cmp.vCmp(null, leftAtomic, rightAtomic), () -> cmp + " of " + pair);
      assertEquals(ieee(cmp, left, right), cmp.gCmp(null, leftAtomic, rightAtomic), () -> cmp + " of " + pair);
    }
    int order = totalOrder(left, right);
    assertEquals(order, Integer.signum(leftAtomic.atomicCmp(rightAtomic)), () -> "total order of " + pair);
    if (order == 0) {
      assertEquals(leftAtomic.hashCode(), rightAtomic.hashCode(), () -> "hash code of " + pair);
    }
  }

  /**
   * F&O 3.1 §4.3.1 op:numeric-equal, §4.3.2 op:numeric-less-than, §4.3.3 op:numeric-greater-than:
   * IEEE 754 comparison, so positive and negative zero are equal and NaN is neither equal to, less
   * than nor greater than any value, itself included.
   */
  @Test
  public void doublesAndFloats() {
    Random random = new Random(SEED);
    double[] values = Arrays.copyOf(SPECIAL_DOUBLES, 90);
    for (int i = SPECIAL_DOUBLES.length; i < values.length; i++) {
      values[i] = i % 2 == 0 ? Double.longBitsToDouble(random.nextLong()) : random.nextInt(20) / 4.0 - 2;
    }
    for (double left : values) {
      for (double right : values) {
        assertIeee(left, right, new Dbl(left), new Dbl(right));
        assertIeee((float) left, (float) right, new Flt((float) left), new Flt((float) right));
        assertIeee((float) left, right, new Flt((float) left), new Dbl(right));
        assertIeee(left, (float) right, new Dbl(left), new Flt((float) right));
      }
    }
  }

  /** The same operators with one xs:integer or xs:decimal operand, promoted by XQuery 3.1 B.1. */
  @Test
  public void exactNumbersAgainstSpecialDoubles() {
    for (int exact : new int[] { 0, 1, -1, 7 }) {
      Atomic[] atomics = { new Int32(exact), new Int64(exact), new Int(BigDecimal.valueOf(exact)), new Dec(BigDecimal
                                                                                                                     .valueOf(exact)) };
      for (Atomic atomic : atomics) {
        for (double special : SPECIAL_DOUBLES) {
          assertIeee(exact, special, atomic, new Dbl(special));
          assertIeee(special, exact, new Dbl(special), atomic);
          assertIeee(exact, (float) special, atomic, new Flt((float) special));
          assertIeee((float) special, exact, new Flt((float) special), atomic);
        }
      }
    }
  }

  /** Exact numeric types among themselves, xs:decimal with different scales of one value included. */
  @Test
  public void exactNumbers() {
    assertOrder(samples(new Random(SEED), 120, (r, i) -> {
      long value = i < 60 ? r.nextInt(9) - 4 : r.nextLong();
      BigDecimal exact = BigDecimal.valueOf(value);
      return switch (i % 5) {
        case 0 -> new Sample<>(BigDecimal.valueOf((int) value), (Atomic) new Int32((int) value));
        case 1 -> new Sample<>(exact, new Int64(value));
        case 2 -> new Sample<>(exact.scaleByPowerOfTen(3), new Int(exact.scaleByPowerOfTen(3)));
        case 3 -> new Sample<>(exact, new Dec(exact.setScale(r.nextInt(4))));
        default -> new Sample<>(exact.movePointLeft(2), new Dec(exact.movePointLeft(2)));
      };
    }), Comparator.<BigDecimal>naturalOrder());
  }

  /** The order of xs:duration is the one of xs:yearMonthDuration and xs:dayTimeDuration where these apply. */
  @Test
  public void durationsAreSortedLikeTheirSubtypes() {
    for (String[] ascending : new String[][] { { "-P2Y", "-P1Y", "-P1M", "P0M", "P1M", "P1Y", "P2Y" }, { "-P2D", "-P1D",
        "-PT1S", "PT0S", "PT1S", "P1D", "P2D" } }) {
      for (int l = 0; l < ascending.length; l++) {
        for (int r = 0; r < ascending.length; r++) {
          assertEquals(Integer.compare(l, r),
                       Integer.signum(new Dur(ascending[l]).atomicCmp(new Dur(ascending[r]))),
                       ascending[l] + " and " + ascending[r]);
        }
      }
    }
  }

  /** {@link AbstractNumeric#UNORDERED}: the sign of a comparison with NaN puts NaN above every other value. */
  @Test
  public void theSignOfAComparisonSortsNaNLast() {
    Atomic[] values = { new Dbl(Double.POSITIVE_INFINITY), new Flt(1), new Int32(1), new Dec(BigDecimal.ONE) };
    for (Atomic value : values) {
      for (Atomic nan : new Atomic[] { new Dbl(Double.NaN), new Flt(Float.NaN) }) {
        assertEquals(AbstractNumeric.UNORDERED, nan.cmp(value));
        assertEquals(-AbstractNumeric.UNORDERED, value.cmp(nan));
      }
    }
  }

  /** F&O 3.1 §8.2.4: durations are equal by value, whatever their types are; the order has to agree with that. */
  @Test
  public void durationsOfDifferentTypes() {
    List<AbstractDuration> durations = new ArrayList<>();
    for (String months : new String[] { "P0M", "-P0M", "P1M", "-P1M", "P12M", "P1Y", "-P13M", "P1Y1M" }) {
      durations.add(new YMD(months));
      durations.add(new Dur(months));
    }
    for (String seconds : new String[] { "PT0S", "-PT0S", "PT0.5S", "-PT1S", "PT60S", "PT1M", "-PT90M", "P1D", "PT24H",
        "-P40D", "P400D" }) {
      durations.add(new DTD(seconds));
      durations.add(new Dur(seconds));
    }
    durations.add(new Dur("P1M1D"));
    durations.add(new Dur("-P1Y1D"));
    for (AbstractDuration left : durations) {
      for (AbstractDuration right : durations) {
        int order = Integer.signum(left.atomicCmp(right));
        assertEquals(left.eq(right), order == 0, left + " " + right);
        assertEquals(left.eq(right), left.equals(right), left + " " + right);
        assertEquals(-order, Integer.signum(right.atomicCmp(left)), left + " " + right);
        for (AbstractDuration third : durations) {
          if (order <= 0 && right.atomicCmp(third) <= 0) {
            assertTrue(left.atomicCmp(third) <= 0, left + " " + right + " " + third);
          }
        }
      }
    }
  }
}
