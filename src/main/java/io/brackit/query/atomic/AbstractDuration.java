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

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;
import io.brackit.query.jdm.Type;

/**
 * @author Sebastian Baechle
 */
public abstract class AbstractDuration extends AbstractAtomic implements Duration {
  /** Equal durations can have different types, and a zero has no sign; the sign of the others is left out. */
  @Override
  public final int hashCode() {
    int months = (getYears() << 4) ^ (getMonths() & 0xff);
    int minutes = (getDays() << 11) ^ ((getHours() & 0xff) << 6) ^ (getMinutes() & 0xff);
    return mix(mix(months) ^ minutes) ^ getMicros();
  }

  /** Spreads the bits over the whole number, so that hash tables of any size can use them. */
  static int mix(int fields) {
    return fields * 0x9E3779B1;
  }

  @Override
  public int cmp(Atomic atomic) throws QueryException {
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE,
                             "Cannot compare '%s with '%s'",
                             type(),
                             atomic.type());
  }

  @Override
  public final boolean eq(Atomic atomic) throws QueryException {
    if (atomic instanceof Duration) {
      Duration other = (Duration) atomic;
      return getYears() == other.getYears() && getMonths() == other.getMonths() && getDays() == other.getDays()
          && getHours() == other.getHours() && getMinutes() == other.getMinutes() && getMicros() == other.getMicros()
          && (isNegative() == other.isNegative() || isZero());
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE,
                             "Cannot compare '%s with '%s'",
                             type(),
                             atomic.type());
  }

  @Override
  public int atomicCmpInternal(Atomic atomic) {
    AbstractDuration other = (AbstractDuration) atomic;
    boolean negative = isNegative();
    if (negative != other.isNegative()) {
      return isZero() && other.isZero() ? 0 : negative ? -1 : 1;
    }
    int res = compareMagnitude(other);
    return negative ? -res : res;
  }

  private int compareMagnitude(AbstractDuration other) {
    if (getYears() != other.getYears()) {
      return getYears() - other.getYears();
    }
    if (getMonths() != other.getMonths()) {
      return getMonths() - other.getMonths();
    }
    if (getDays() != other.getDays()) {
      return getDays() - other.getDays();
    }
    if (getHours() != other.getHours()) {
      return getHours() - other.getHours();
    }
    if (getMinutes() != other.getMinutes()) {
      return getMinutes() - other.getMinutes();
    }
    if (getMicros() != other.getMicros()) {
      return getMicros() - other.getMicros();
    }
    return 0;
  }

  /** Durations of all three types can be equal (F&amp;O 3.1 §8.2.4), so they have one code. */
  @Override
  public final int atomicCode() {
    return Type.DUR_CODE;
  }

  /** A duration of length zero has no sign: {@code -PT0S eq PT0S}. */
  final boolean isZero() {
    return getYears() == 0 && getMonths() == 0 && getDays() == 0 && getHours() == 0 && getMinutes() == 0 && getMicros()
        == 0;
  }

  protected abstract boolean zeroMonthsWhenZero();

  @Override
  public final String stringValue() {
    boolean fieldSet = false;
    boolean timeSet = false;
    StringBuilder out = !isNegative() || isZero() ? new StringBuilder("P") : new StringBuilder("-P");
    short years = getYears();
    byte months = getMonths();
    int days = getDays();
    byte hours = getHours();
    byte minutes = getMinutes();
    int micros = getMicros();

    if (years != 0) {
      out.append(years);
      out.append('Y');
      fieldSet = true;
    }
    if (months != 0) {
      out.append(months);
      out.append('M');
      fieldSet = true;
    }
    if (days != 0) {
      out.append(days);
      out.append('D');
      fieldSet = true;
    }
    if (hours != 0) {
      if (!timeSet) {
        out.append('T');
        timeSet = true;
      }
      out.append(hours);
      out.append('H');
      fieldSet = true;
    }
    if (minutes != 0) {
      if (!timeSet) {
        out.append('T');
        timeSet = true;
      }
      out.append(minutes);
      out.append('M');
      fieldSet = true;
    }
    if (micros != 0) {
      if (!timeSet) {
        out.append('T');
        timeSet = true;
      }
      int seconds = micros / 1000000;
      out.append(seconds);
      int remainder = micros - seconds * 1000000;
      if (remainder != 0) {
        // Fractional seconds: see AbstractTimeInstant.fractionalSecondsString (bare-int append
        // dropped leading zeros and kept trailing ones).
        out.append('.');
        out.append(AbstractTimeInstant.fractionalSecondsString(remainder));
      }
      out.append('S');
      fieldSet = true;
    }
    if (!fieldSet) {
      out.append(zeroMonthsWhenZero() ? "0M" : "T0S");
    }

    return out.toString();
  }

  @Override
  public final boolean booleanValue() throws QueryException {
    throw new QueryException(ErrorCode.ERR_INVALID_ARGUMENT_TYPE, "Effective boolean value of duration is undefined.");
  }
}
