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

import java.math.BigDecimal;
import java.math.RoundingMode;

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;
import io.brackit.query.jdm.Facets;
import io.brackit.query.jdm.Type;

/**
 * @author Sebastian Baechle
 */
public abstract class AbstractNumeric extends AbstractAtomic implements Numeric {

  /**
   * Only doubles/floats can be NaN — dispatch on the DblNumeric/FltNumeric INTERFACES first
   * (document-sourced wrapper atomics are not the concrete Dbl/Flt classes) so hot
   * comparator/aggregation paths never pay an Int/Dec doubleValue() conversion.
   */
  public static boolean isNaN(final Atomic a) {
    return (a instanceof DblNumeric || a instanceof FltNumeric) && Double.isNaN(((Numeric) a).doubleValue());
  }

  /**
   * Magnitude of the result of {@link Atomic#cmp(Atomic)} if an operand is NaN. NaN is not ordered
   * (F&O 3.1 §4.3), so no comparison operator but {@code ne} holds for such a result. It travels in
   * the result so that an operator needs no further look at its operands. Its sign puts NaN above every
   * other value, for callers that sort by it.
   */
  public static final int UNORDERED = Integer.MAX_VALUE;

  /** Value comparison, F&O 3.1 §4.3: both zeros are equal, NaN is {@link #UNORDERED}. */
  protected static int compareValues(double a, double b) {
    return a < b ? -1 : a > b ? 1 : a == b ? 0 : a != a ? UNORDERED : -UNORDERED;
  }

  /**
   * Total order for sorting, grouping and hashing: both zeros are equal, NaN is equal to itself and
   * greater than everything else.
   */
  protected static int compareTotal(double a, double b) {
    return a < b ? -1 : a > b ? 1 : a == b ? 0 : Double.compare(a, b);
  }

  /**
   *
   */
  private static final int INTEGER_DIV_SCALE = 18;

  @Override
  public final int atomicCode() {
    return Type.NUMERIC_CODE;
  }

  protected Atomic validate(Type baseType, Numeric value) throws QueryException {
    Type type = value.type();
    if (type == baseType) {
      return value;
    }
    if (type.getPrimitiveBase() != baseType && type.instanceOf(baseType)) {
      throw new QueryException(ErrorCode.BIT_DYN_RT_ILLEGAL_STATE_ERROR,
                               "Type '%s' is not a subtype of '%s",
                               type,
                               baseType);
    }
    Facets facets = type.getFacets();
    if (facets.maxExclusive != null) {
      if (value.cmp(facets.maxExclusive) >= 0) {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST,
                                 "Value %s is too large for type '%s'",
                                 value,
                                 type);
      }
    }
    if (facets.maxInclusive != null) {
      if (value.cmp(facets.maxInclusive) > 0) {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST,
                                 "Value %s is too large for type '%s'",
                                 value,
                                 type);
      }
    }
    if (facets.minExclusive != null) {
      if (value.cmp(facets.minExclusive) <= 0) {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST,
                                 "Value %s is too small for type '%s'",
                                 value,
                                 type);
      }
    }
    if (facets.minInclusive != null) {
      if (value.cmp(facets.minInclusive) < 0) {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST,
                                 "Value %s is too small for type '%s'",
                                 value,
                                 type);
      }
    }
    if (facets.enumeration != null) {
      boolean valid = false;
      for (Atomic a : facets.enumeration) {
        if (a.cmp(value) == 0) {
          valid = true;
          break;
        }
      }
      if (!valid) {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST,
                                 "Value %s is not allowed in type '%s'",
                                 value,
                                 type);
      }
    }

    return value;
  }

  protected final Numeric addDouble(double a, double b) {
    return new Dbl(a + b);
  }

  protected final Numeric addFloat(float a, float b) {
    return new Flt(a + b);
  }

  protected final Numeric addInt(int a, int b) {
    int r = a + b;
    if (b >= 0 ? r < a : r > a) {
      // overflow escalate to long
      return new Int64((long) a + (long) b);
    }
    return 0 <= r && r <= 20 ? Int32.ZERO_TO_TWENTY[r] : new Int32(r);
  }

  protected final Numeric addLong(long a, long b) {
    long r = a + b;
    if (b >= 0 ? r < a : r > a) {
      // overflow escalate to BigDecimal
      return new Int(new BigDecimal(a).add(new BigDecimal(b)));
    }
    return new Int64(r);
  }

  protected final Numeric addBigDecimal(BigDecimal a, BigDecimal b, boolean isDecimal) {
    return isDecimal ? new Dec(a.add(b)) : new Int(a.add(b));
  }

  protected final Numeric subtractDouble(double a, double b) {
    return new Dbl(a - b);
  }

  protected final Numeric subtractFloat(float a, float b) {
    return new Flt(a - b);
  }

  protected final Numeric subtractInt(int a, int b) {
    int r = a - b;
    if (b >= 0 ? r >= a : r <= a) {
      // overflow escalate to long
      return new Int64((long) a - (long) b);
    }
    return new Int32(r);
  }

  protected final Numeric subtractLong(long a, long b) {
    long r = a - b;
    if (b >= 0 ? r >= a : r <= a) {
      // overflow escalate to BigDecimal
      return new Int(new BigDecimal(a).subtract(new BigDecimal(b)));
    }
    return new Int64(r);
  }

  protected final Numeric subtractBigDecimal(BigDecimal a, BigDecimal b, boolean isDecimal) {
    return isDecimal ? new Dec(a.subtract(b)) : new Int(a.subtract(b));
  }

  protected final Numeric multiplyDouble(double a, double b) {
    return new Dbl(a * b);
  }

  protected final Numeric multiplyFloat(float a, float b) {
    return new Flt(a * b);
  }

  protected final Numeric multiplyInt(int a, int b) {
    int r = a * b;
    if (b != 0 && r / b != a) {
      // overflow escalate to long
      return new Int64((long) a * (long) b);
    }
    return new Int32(r);
  }

  protected final Numeric multiplyLong(long a, long b) {
    long r = a * b;
    if (b != 0 && r / b != a) {
      // overflow escalate to BigDecimal
      return new Int(new BigDecimal(a).multiply(new BigDecimal(b)));
    }
    return new Int64(r);
  }

  protected final Numeric multiplyBigDecimal(BigDecimal a, BigDecimal b, boolean isDecimal) {
    return isDecimal ? new Dec(a.multiply(b)) : new Int(a.multiply(b));
  }

  protected final Numeric divideDouble(double a, double b) {
    if (b == 0) {
      return a < 0 ? Dbl.NINF : a == 0 ? Dbl.NaN : Dbl.PINF;
    }

    if (Double.isInfinite(a) && Double.isInfinite(b)) {
      return Dbl.NaN;
    }

    return new Dbl(a / b);
  }

  protected final Numeric divideFloat(float a, float b) {
    if (b == 0) {
      return a < 0 ? Flt.NINF : a == 0 ? Flt.NaN : Flt.PINF;
    }

    if (Float.isInfinite(a) && Float.isInfinite(b)) {
      return Flt.NaN;
    }

    return new Flt(a / b);
  }

  protected final Numeric divideInt(int a, int b) throws QueryException {
    if (b == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }
    if (a % b == 0) {
      return new Int32(a / b);
    }
    return new Dec(new BigDecimal(a).divide(new BigDecimal(b), INTEGER_DIV_SCALE, RoundingMode.HALF_EVEN));
  }

  protected final Numeric divideLong(long a, long b) throws QueryException {
    if (b == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }
    if (a % b == 0) {
      return new Int64(a / b);
    }
    return new Dec(new BigDecimal(a).divide(new BigDecimal(b), INTEGER_DIV_SCALE, RoundingMode.HALF_EVEN));
  }

  protected final Numeric divideBigDecimal(BigDecimal a, BigDecimal b, boolean isDecimal) throws QueryException {
    if (b.compareTo(BigDecimal.ZERO) == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }

    // Exact quotient when the division terminates; otherwise round to the same
    // 18-digit scale the integer-division path uses. The historical scale rule
    // `a.scale() - b.scale()` (the MULTIPLICATION scale identity, negated) was
    // catastrophically wrong for xs:decimal operands: `1.0 div 2.0` evaluated
    // to scale 0 and HALF_EVEN-rounded 0.5 to **0**; `10.2 div 4` returned 2.6
    // instead of 2.55. XQuery F&O leaves xs:decimal division precision
    // implementation-defined, but a terminating quotient must not be rounded
    // away.
    try {
      return new Dec(a.divide(b));
    } catch (final ArithmeticException nonTerminating) {
      return new Dec(a.divide(b, INTEGER_DIV_SCALE, RoundingMode.HALF_EVEN));
    }
  }

  protected final Numeric idivideDouble(double a, double b) throws QueryException {
    return truncate(a / b, b);
  }

  protected final Numeric idivideFloat(float a, float b) throws QueryException {
    return truncate(a / b, b);
  }

  /** The integer part of a quotient (F&O 3.1 §4.2.5). It is exact also where it is larger than a long. */
  @SuppressWarnings("java:S2111") // Preserve the exact binary quotient, including integer bits beyond long range.
  private static Numeric truncate(double quotient, double divisor) throws QueryException {
    final int i = (int) quotient;
    // a saturated int is not the integer part, and NaN is not equal to anything
    if (Math.abs(quotient - i) < 1) {
      return new Int32(i);
    }
    if (divisor == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }
    if (!Double.isFinite(quotient)) {
      throw new QueryException(ErrorCode.ERR_NUMERIC_OVERFLOW_UNDERFLOW,
                               "The quotient %s of an integer division is no integer",
                               quotient);
    }
    return Math.abs(quotient) < 0x1p63 ? new Int64((long) quotient) : new Int(new BigDecimal(quotient));
  }

  protected final Numeric idivideInt(int a, int b) throws QueryException {
    if (b == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }
    return new Int32(a / b);
  }

  protected final Numeric idivideLong(long a, long b) throws QueryException {
    if (b == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }
    return new Int64(a / b);
  }

  protected final Numeric idivideBigDecimal(BigDecimal a, BigDecimal b) throws QueryException {
    if (b.compareTo(BigDecimal.ZERO) == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }

    return new Int(a.divideToIntegralValue(b));
  }

  protected final Numeric modDouble(double a, double b) {
    return new Dbl(a % b);
  }

  protected final Numeric modFloat(float a, float b) {
    return new Flt(a % b);
  }

  protected final Numeric modInt(int a, int b) throws QueryException {
    if (b == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }
    return new Int32(a % b);
  }

  protected final Numeric modLong(long a, long b) throws QueryException {
    if (b == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }
    return new Int64(a % b);
  }

  protected final Numeric modBigDecimal(BigDecimal a, BigDecimal b, boolean isDecimal) throws QueryException {
    if (b.compareTo(BigDecimal.ZERO) == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }

    // mod yields xs:decimal when either operand is a decimal, xs:integer when both are integers.
    return isDecimal ? new Dec(a.remainder(b)) : new Int(a.remainder(b));
  }

  /**
   * Cast of a finite xs:double or xs:float other than zero to xs:string, F&O 3.1 §19.1.2: written like
   * an xs:decimal if its absolute value is at least 0.000001 and less than 1000000, otherwise in the
   * canonical representation of XML Schema with a mantissa and an exponent.
   *
   * @param value    the value, an xs:float widened to double
   * @param shortest {@link Double#toString(double)} or {@link Float#toString(float)} of the value: the
   *                 fewest digits that read back as the same value, in scientific notation outside of
   *                 [0.001, 10000000)
   */
  protected static String toLexical(double value, String shortest) {
    double magnitude = Math.abs(value);
    int exponent = shortest.indexOf('E');
    if (magnitude >= 1e-6 && magnitude < 1e6) {
      if (exponent == -1) {
        return shortest.endsWith(".0") ? shortest.substring(0, shortest.length() - 2) : shortest;
      }
      return shiftPointLeft(shortest, exponent);
    }
    return exponent == -1 ? toMillions(shortest) : shortest;
  }

  /** {@code d.dddE-n}, n from 4 to 6, as a decimal fraction without an exponent. */
  private static String shiftPointLeft(String shortest, int exponent) {
    int first = shortest.charAt(0) == '-' ? 1 : 0;
    StringBuilder decimal = new StringBuilder(32).append(shortest, 0, first).append("0.");
    for (int zeros = shortest.charAt(exponent + 2) - '1'; zeros > 0; zeros--) {
      decimal.append('0');
    }
    decimal.append(shortest.charAt(first));
    if (!shortest.startsWith(".0E", first + 1)) {
      decimal.append(shortest, first + 2, exponent);
    }
    return decimal.toString();
  }

  /** {@code ddddddd.ddd}, seven digits before the point, with the mantissa {@code d.ddd} and E6. */
  private static String toMillions(String shortest) {
    int first = shortest.charAt(0) == '-' ? 1 : 0;
    int point = first + 7;
    StringBuilder canonical = new StringBuilder(32).append(shortest, 0, first + 1)
                                                   .append('.')
                                                   .append(shortest, first + 1, point)
                                                   .append(shortest, point + 1, shortest.length());
    int end = canonical.length();
    while (canonical.charAt(end - 1) == '0' && canonical.charAt(end - 2) != '.') {
      end--;
    }
    canonical.setLength(end);
    return canonical.append("E6").toString();
  }

  /** Removes the trailing zeros after the point of a number written without an exponent. */
  protected final String killTrailingZeros(String s) {
    int len = s.length() - 1;
    int pos = len;
    if (len <= 1) {
      return s;
    }
    while (pos >= 0 && s.charAt(pos) == '0') {
      pos--;
    }
    if (pos > 0 && s.charAt(pos) == '.') {
      pos--;
    }
    return pos == len ? s : s.substring(0, pos + 1);
  }

  @Override
  public final int hashCode() {
    // Use same hash code as in OpenJDK's java.lang.Double, with one hash code for both zeros:
    // -0.0 + 0.0 is 0.0
    long bits = Double.doubleToLongBits(doubleValue() + 0.0);
    return (int) (bits ^ bits >>> 32);
  }

  /**
   * Rounds to a number of digits after the decimal point, or before it if negative; of two values that are equally
   * near, the one with an even last digit is taken (F&O 3.1 §4.4.5).
   */
  static BigDecimal roundHalfToEven(BigDecimal value, int precision) {
    if (precision >= value.scale()) {
      return value;
    }
    if (precision < (long) value.scale() - value.precision()) {
      // the value is less than half of the unit to which it is rounded
      return BigDecimal.ZERO;
    }
    return value.setScale(precision, RoundingMode.HALF_EVEN);
  }

  static Numeric roundHalfToEven(IntNumeric value, int precision) throws QueryException {
    if (precision >= 0) {
      return value;
    }
    final BigDecimal rounded = roundHalfToEven(value.decimalValue(), precision);
    return rounded.precision() - (long) rounded.scale() < 19 ? new Int64(rounded.longValue()) : new Int(rounded);
  }

  /** @param value neither zero nor infinite nor NaN */
  @SuppressWarnings("java:S2111") // Rounding must use the binary value, not its shortest decimal representation.
  static double roundHalfToEven(double value, int precision) {
    if (precision >= 0 && precision <= 22) {
      // the powers of ten up to 10^22 are exact
      final double factor = Math.pow(10, precision);
      final double scaled = value * factor;
      final double rounded = Math.rint(scaled);
      // unless the product is so near to the middle of two integers that its own rounding can matter
      if (Math.abs(scaled) < 0x1p40 && Math.abs(Math.abs(scaled - rounded) - 0.5) > 0x1p-13) {
        return rounded / factor;
      }
    }
    return Math.copySign(roundHalfToEven(new BigDecimal(value), precision).doubleValue(), value);
  }
}
