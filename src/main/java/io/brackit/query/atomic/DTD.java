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
import io.brackit.query.jdm.Type;

/**
 * @author Sebastian Baechle
 */
public class DTD extends AbstractDuration {
  private final int days; // no wrap to month on overflow; widened from short so dateTime
                         // subtractions across long timespans don't wrap silently.

  private final byte hours; // bits 0..6: hour magnitude (0..23 -> day wrap on overflow);
                           // bit 7: duration sign, separate from the magnitude.

  private final byte minutes; // 0..59 -> hour wrap on overflow

  private final int micros; // 0..59,999,999 -> minute wrap on overflow

  private class DTDDur extends DTD {
    private final Type type;

    public DTDDur(boolean negative, int days, byte hours, byte minutes, int micros, Type type) {
      super(negative, days, hours, minutes, micros);
      this.type = type;
    }

    @Override
    public Type type() {
      return this.type;
    }
  }

  public DTD(boolean negative, int days, byte hours, byte minutes, int micros) {
    this.days = days;
    this.hours = !negative ? hours : (byte) (hours | 0x80);
    this.minutes = minutes;
    this.micros = micros;
  }

  public DTD(String str) throws QueryException {
    // xs:dayTimeDuration is xs:duration restricted to {D, H, M, S} components.
    // Delegate the lexical parse to Dur and reject any year/month part — this
    // collapses two structurally identical parsers into one and prevents the
    // pair from drifting independently.
    final Dur dur = new Dur(str);
    if (dur.getYears() != 0 || dur.getMonths() != 0) {
      throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Cannot cast '%s' to xs:dayTimeDuration", str);
    }
    final byte magnitudeHours = dur.getHours();
    this.days = dur.getDays();
    this.hours = dur.isNegative() ? (byte) (magnitudeHours | 0x80) : magnitudeHours;
    this.minutes = dur.getMinutes();
    this.micros = dur.getMicros();
  }

  @Override
  public Atomic asType(Type type) throws QueryException {
    return type.instanceOf(type)
        ? new DTDDur(hours < 0, days, (byte) (hours & 0x7F), minutes, micros, type)
        : new Dur(hours < 0, (short) 0, (byte) 0, days, (byte) (hours & 0x7F), minutes, micros).asType(type);
  }

  @Override
  protected boolean zeroMonthsWhenZero() {
    return false;
  }

  @Override
  public int cmp(Atomic atomic) throws QueryException {
    // Note: The base type xs:duration is not ordered, i.e. it does
    // not support the <,<=,>,>= relationships but only tests for
    // equality. It must be ensured by the caller that an appropriate
    // error is raised.
    if (!(atomic instanceof DTD)) {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE,
                               "Cannot compare '%s with '%s'",
                               type(),
                               atomic.type());
    }
    return atomicCmpInternal(atomic);
  }

  @Override
  public int atomicCmpInternal(Atomic atomic) {
    if (!(atomic instanceof DTD other)) {
      return super.atomicCmpInternal(atomic);
    }
    int res = Long.compare(signedMinutes(), other.signedMinutes());
    return res != 0 ? res : Integer.compare(signedMicros(), other.signedMicros());
  }

  /**
   * The whole minutes of this duration, with its sign. The full length in microseconds does not fit
   * into a long for every value, so the rest is compared on its own.
   */
  private long signedMinutes() {
    long total = (days * 24L + (hours & 0x7F)) * 60L + minutes;
    return hours < 0 ? -total : total;
  }

  private int signedMicros() {
    return hours < 0 ? -micros : micros;
  }

  @Override
  public Type type() {
    return Type.DTD;
  }

  public DTD add(DTD other) throws QueryException {
    return of(signedDays() + other.signedDays(), signedMicrosOfDay() + other.signedMicrosOfDay());
  }

  public DTD subtract(DTD other) throws QueryException {
    return of(signedDays() - other.signedDays(), signedMicrosOfDay() - other.signedMicrosOfDay());
  }

  @SuppressWarnings("java:S2111") // Scale by the exact binary operand before rounding to microseconds.
  public DTD multiply(Dbl dbl) throws QueryException {
    final double v = dbl.doubleValue();
    if (Double.isNaN(v)) {
      throw new QueryException(ErrorCode.ERR_PARAMETER_NAN);
    }
    if (Double.isInfinite(v)) {
      throw new QueryException(ErrorCode.ERR_OVERFLOW_UNDERFLOW_IN_DURATION);
    }
    final double product = approximateMicros() * v;
    return isExact(product) ? of(0, Math.round(product)) : of(totalMicros().multiply(new BigDecimal(v)));
  }

  @SuppressWarnings("java:S2111") // Divide by the exact binary operand before rounding to microseconds.
  public DTD divide(Dbl dbl) throws QueryException {
    final double v = dbl.doubleValue();
    if (Double.isNaN(v)) {
      throw new QueryException(ErrorCode.ERR_PARAMETER_NAN);
    }
    if (v == 0) {
      throw new QueryException(ErrorCode.ERR_OVERFLOW_UNDERFLOW_IN_DURATION);
    }
    if (Double.isInfinite(v)) {
      return of(0, 0);
    }
    final double quotient = approximateMicros() / v;
    return isExact(quotient)
        ? of(0, Math.round(quotient))
        : of(totalMicros().divide(new BigDecimal(v), 1, RoundingMode.DOWN));
  }

  public Numeric divide(DTD dur) throws QueryException {
    final BigDecimal divisor = dur.totalMicros();
    if (divisor.signum() == 0) {
      throw new QueryException(ErrorCode.ERR_DIVISION_BY_ZERO);
    }
    return new Dec(totalMicros()).div(new Dec(divisor));
  }

  /** The duration of the days and microseconds together, which can have different signs. */
  private static DTD of(long days, long micros) throws QueryException {
    days += Math.floorDiv(micros, MICROS_PER_DAY);
    micros = Math.floorMod(micros, MICROS_PER_DAY);
    final boolean negative = days < 0;
    if (negative) {
      days = -days;
      if (micros != 0) { // a day less, and the rest of this day
        days--;
        micros = MICROS_PER_DAY - micros;
      }
    }
    if (days > Integer.MAX_VALUE) {
      throw new QueryException(ErrorCode.ERR_OVERFLOW_UNDERFLOW_IN_DURATION);
    }
    return new DTD(negative,
                   (int) days,
                   (byte) (micros / MICROS_PER_HOUR),
                   (byte) (micros / MICROS_PER_MINUTE % 60),
                   (int) (micros % MICROS_PER_MINUTE));
  }

  private static DTD of(BigDecimal micros) throws QueryException {
    if (micros.abs().compareTo(MAX_MICROS) > 0) {
      throw new QueryException(ErrorCode.ERR_OVERFLOW_UNDERFLOW_IN_DURATION);
    }
    final BigDecimal[] parts = micros.setScale(0, RoundingMode.HALF_UP).divideAndRemainder(BIG_MICROS_PER_DAY);
    return of(parts[0].longValue(), parts[1].longValue());
  }

  private long signedDays() {
    return isNegative() ? -getDays() : getDays();
  }

  private long signedMicrosOfDay() {
    final long micros = getHours() * MICROS_PER_HOUR + getMinutes() * MICROS_PER_MINUTE + getMicros();
    return isNegative() ? -micros : micros;
  }

  private double approximateMicros() {
    return signedDays() * (double) MICROS_PER_DAY + signedMicrosOfDay();
  }

  /** True if the product or quotient, and with it the operand that it comes from, is precise to the microsecond. */
  private boolean isExact(double result) {
    return Math.abs(result) < MAX_EXACT && getDays() < MAX_EXACT_DAYS;
  }

  private BigDecimal totalMicros() {
    if (getDays() < MAX_LONG_DAYS) {
      return BigDecimal.valueOf(signedDays() * MICROS_PER_DAY + signedMicrosOfDay());
    }
    return BigDecimal.valueOf(signedDays()).multiply(BIG_MICROS_PER_DAY).add(BigDecimal.valueOf(signedMicrosOfDay()));
  }

  private static final long MICROS_PER_MINUTE = 60_000_000L;
  private static final long MICROS_PER_HOUR = MICROS_PER_MINUTE * 60L;
  private static final long MICROS_PER_DAY = MICROS_PER_HOUR * 24L;
  private static final BigDecimal BIG_MICROS_PER_DAY = BigDecimal.valueOf(MICROS_PER_DAY);
  private static final BigDecimal MAX_MICROS = BigDecimal.valueOf(1L << 31).multiply(BIG_MICROS_PER_DAY);
  /** A double holds each integer below it. */
  private static final double MAX_EXACT = 1L << 53;
  private static final int MAX_EXACT_DAYS = 100_000;
  private static final int MAX_LONG_DAYS = 100_000_000;

  @Override
  public boolean isNegative() {
    return hours < 0;
  }

  @Override
  public byte getMonths() {
    return 0;
  }

  @Override
  public short getYears() {
    return 0;
  }

  @Override
  public int getDays() {
    return days;
  }

  @Override
  public byte getHours() {
    return (byte) (hours & 0x7F);
  }

  @Override
  public byte getMinutes() {
    return minutes;
  }

  @Override
  public int getMicros() {
    return micros;
  }
}
