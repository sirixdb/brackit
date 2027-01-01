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

import java.util.TimeZone;

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;
import io.brackit.query.jdm.Type;

/**
 * @author Sebastian Baechle
 */
public abstract class AbstractTimeInstant extends AbstractAtomic implements TimeInstant {
  public static final DTD UTC_TIMEZONE = new DTD(false, (byte) 0, (byte) 0, (byte) 0, (byte) 0);

  public static final DTD MIN_TIMEZONE = new DTD(true, (byte) 14, (byte) 0, (byte) 0, (byte) 0);

  public static final DTD MAX_TIMEZONE = new DTD(false, (byte) 14, (byte) 0, (byte) 0, (byte) 0);

  private static final int MINUTES_PER_DAY = 24 * 60;

  /**
   * The timezone of this machine when the class was loaded.
   *
   * @deprecated No query depends on it: the implicit timezone is {@link #UTC_TIMEZONE}.
   */
  @Deprecated
  public static DTD LOCAL_TIMEZONE;

  static {
    int offset = TimeZone.getDefault().getOffset(System.currentTimeMillis());
    int magnitude = Math.abs(offset);
    int hours = fQuotient(magnitude, 3600000);
    int remainder = modulo(magnitude, 3600000);
    int minutes = fQuotient(remainder, 60000);
    remainder = modulo(remainder, 60000);
    int micros = remainder * 1000;
    LOCAL_TIMEZONE = new DTD(offset < 0, 0, (byte) hours, (byte) minutes, micros);
  }

  /** Equal points in time have one hash, whatever timezone they are written with. */
  @Override
  public final int hashCode() {
    final DTD timezone = getTimezone();
    if (timezone == null || timezone == UTC_TIMEZONE) {
      return hash(getYear(), getMonth(), getDay(), getHours(), getMinutes(), getMicros());
    }
    final int offset = timezone.getHours() * 60 + timezone.getMinutes();
    final int minutes = getHours() * 60 + getMinutes() + (timezone.isNegative() ? offset : -offset);
    if (minutes >= 0 && minutes < MINUTES_PER_DAY) {
      return hash(getYear(), getMonth(), getDay(), minutes / 60, minutes % 60, getMicros());
    }
    return hashOfOtherDay(minutes);
  }

  /** The hash of a point in time that is on another day in UTC, the given minutes after the start of the day here. */
  private int hashOfOtherDay(int minutes) {
    // a type without month or day counts them from 0, the calendar from 1
    final int firstMonth = Math.min(getMonth(), 1);
    final int firstDay = Math.min(getDay(), 1);
    int year = getYear();
    int month = getMonth() - firstMonth + 1;
    int day = getDay() - firstDay + 1 + Math.floorDiv(minutes, MINUTES_PER_DAY);
    if (day < 1) {
      month--;
      if (month < 1) {
        month = 12;
        year--;
      }
      day += maxDayInMonth(year, month);
    } else if (day > maxDayInMonth(year, month)) {
      day -= maxDayInMonth(year, month);
      month++;
      if (month > 12) {
        month = 1;
        year++;
      }
    }
    final int minutesOfDay = Math.floorMod(minutes, MINUTES_PER_DAY);
    return hash(year, month - 1 + firstMonth, day - 1 + firstDay, minutesOfDay / 60, minutesOfDay % 60, getMicros());
  }

  private static int hash(int year, int month, int day, int hours, int minutes, int micros) {
    final int days = (year << 9) ^ (month << 5) ^ day;
    return AbstractDuration.mix((days << 11) ^ (hours << 6) ^ minutes) ^ micros;
  }

  protected DTD parseTimezone(String str, char[] charArray, int pos, int length) throws QueryException {
    boolean negative = false;
    byte hour = 0;
    byte minute = 0;

    if (charArray[pos] == 'Z') {
      // UTC
      pos++;
    } else if (charArray[pos] == '+' || charArray[pos] == '-') {
      negative = charArray[pos++] == '-';

      // parse hour
      int start = pos;
      while (pos < length && '0' <= charArray[pos] && charArray[pos] <= '9')
        pos++;
      int end = pos;
      int v = end - start == 2 ? Integer.parseInt(str.substring(start, end)) : -1;
      if (v < 0 || v > 24) {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST,
                                 "Cannot cast '%s' to xs:dateTime: illegal hour",
                                 str);
      }
      hour = (byte) v;

      // consume ':'
      if (pos >= length || charArray[pos++] != ':') {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Illegal hour in timezone: %s", str);
      }

      // parse minute
      start = pos;
      while (pos < length && '0' <= charArray[pos] && charArray[pos] <= '9')
        pos++;
      end = pos;
      v = end - start == 2 ? Integer.parseInt(str.substring(start, end)) : -1;
      if (v < 0 || v > 59) {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Illegal minute in timezone: %s", str);
      }
      minute = (byte) v;
    } else {
      throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Illegal timezone: %s", str);
    }

    if (pos != length) {
      throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Illegal timezone: %s", str);
    }

    if (hour == 0 && minute == 0) {
      return UTC_TIMEZONE;
    }

    return new DTD(negative, 0, hour, minute, 0);
  }

  /** F&O 3.1 §9.4: the order of the points in time. A value without a timezone is one in the implicit timezone, UTC. */
  protected int cmp(AbstractTimeInstant other) {
    // Overwhelmingly both have the same timezone or none. The same offset on both sides cannot change their order.
    if (sameOffset(getTimezone(), other.getTimezone())) {
      return compareFields(this, other);
    }
    return Long.compare(instant(), other.instant());
  }

  /**
   * The point in time in microseconds of UTC. A type without year, month or day has the same reference value for all
   * of its instances, so that two of them compare as the specification says.
   */
  private long instant() {
    final long days = julianDayNumber(getYear(), Math.max(getMonth(), 1), Math.max(getDay(), 1));
    long minutes = (days * 24 + getHours()) * 60 + getMinutes();
    final DTD timezone = getTimezone();
    if (timezone != null) {
      final int offset = timezone.getHours() * 60 + timezone.getMinutes();
      minutes += timezone.isNegative() ? offset : -offset;
    }
    return minutes * 60_000_000 + getMicros();
  }

  private int compareFields(TimeInstant a, TimeInstant b) {
    int res = a.getYear() - b.getYear();
    if (res != 0) {
      return res;
    }
    res = a.getMonth() - b.getMonth();
    if (res != 0) {
      return res;
    }
    res = a.getDay() - b.getDay();
    if (res != 0) {
      return res;
    }
    res = a.getHours() - b.getHours();
    if (res != 0) {
      return res;
    }
    res = a.getMinutes() - b.getMinutes();
    if (res != 0) {
      return res;
    }
    res = a.getMicros() - b.getMicros();
    return res;
  }

  protected AbstractTimeInstant add(boolean negate, Duration duration, DTD newTimezone) {
    short durationYears = duration.getYears();
    byte durationMonths = duration.getMonths();
    int durationDays = duration.getDays();
    byte durationHours = duration.getHours();
    byte durationMinutes = duration.getMinutes();
    int durationMicros = duration.getMicros();

    if (negate) {
      durationYears *= -1;
      durationMonths *= -1;
      durationDays *= -1;
      durationHours *= -1;
      durationMinutes *= -1;
      durationMicros *= -1;
    }

    int temp = getMonth() + durationMonths;
    int newMonth = modulo(temp, 1, 13);
    int carry = fQuotient(temp, 1, 13);
    int newYear = getYear() + durationYears + carry;

    temp = getMicros() + durationMicros;
    int newMicros = modulo(temp, 60000000);
    carry = fQuotient(temp, 60000000);

    temp = getMinutes() + durationMinutes + carry;
    int newMinutes = modulo(temp, 60);
    carry = fQuotient(temp, 60);

    temp = getHours() + durationHours + carry;
    int newHours = modulo(temp, 24);
    carry = fQuotient(temp, 24);

    byte maxDayInMonth = maxDayInMonth(newYear, newMonth);
    int newDays = (getDay() > maxDayInMonth ? maxDayInMonth : getDay() < 1 ? 1 : getDay()) + durationDays + carry;

    // Day-of-month is 1..maxDayInMonth (NOT 0..maxDayInMonth-1). Two pre-fix bugs:
    //
    //  * `newDays < 0` let newDays == 0 escape the loop, producing invalid 0th-of-month
    //    dates (e.g. `2026-05-01 - PT2H` came out as `2026-05-00T23:00:00`).
    //  * `maxDayInMonth(newYear, newMonth - 1)` computed the previous month's day count
    //    before adjusting for January, where newMonth-1 == 0 — undefined month index.
    //    The newYear/newMonth update happened AFTER the lookup, so a borrow at January
    //    of any year sampled month 0 of the same year.
    //
    // Compute the previous/next (year, month) FIRST, then look up its day count.
    while (true) {
      if (newDays < 1) {
        int prevMonth = newMonth - 1;
        int prevYear = newYear;
        if (prevMonth < 1) {
          prevMonth = 12;
          prevYear -= 1;
        }
        newDays += maxDayInMonth(prevYear, prevMonth);
        newMonth = prevMonth;
        newYear = prevYear;
      } else if (newDays > maxDayInMonth(newYear, newMonth)) {
        newDays -= maxDayInMonth(newYear, newMonth);
        int nextMonth = newMonth + 1;
        int nextYear = newYear;
        if (nextMonth > 12) {
          nextMonth = 1;
          nextYear += 1;
        }
        newMonth = nextMonth;
        newYear = nextYear;
      } else {
        break;
      }
    }

    return create((short) newYear,
                  (byte) newMonth,
                  (byte) newDays,
                  (byte) newHours,
                  (byte) newMinutes,
                  newMicros,
                  newTimezone);
  }

  protected DTD subtract(AbstractTimeInstant b) {
    AbstractTimeInstant a = this;

    if (a.getTimezone() != null) {
      a = a.canonicalize();
    }
    if (b.getTimezone() != null) {
      b = b.canonicalize();
    }

    // Ensure a >= b so the rest of the routine computes |a - b|; remember the sign.
    boolean negative = false;
    if (a.cmp(b) < 0) {
      AbstractTimeInstant tmp = a;
      a = b;
      b = tmp;
      negative = true;
    }

    // Date subtraction via Julian Day Numbers — eliminates the field-by-field borrow logic
    // (and its bugs) for the y/m/d component. Time-of-day is handled with a simple borrow.
    long dayDiff = julianDayNumber(a.getYear(), a.getMonth(), a.getDay()) - julianDayNumber(b.getYear(),
                                                                                            b.getMonth(),
                                                                                            b.getDay());

    int micros = a.getMicros() - b.getMicros();
    int minutes = a.getMinutes() - b.getMinutes();
    int hours = a.getHours() - b.getHours();

    if (micros < 0) {
      micros += 60_000_000;
      minutes -= 1;
    }
    if (minutes < 0) {
      minutes += 60;
      hours -= 1;
    }
    if (hours < 0) {
      hours += 24;
      dayDiff -= 1;
    }
    // dayDiff cannot go negative here because a >= b after the swap.

    // DTD's days field is now int (widened from short); Integer.MAX_VALUE days is
    // ~5.8 million years, more than enough for any realistic dateTime subtraction. We
    // still defend against overflow on the long → int narrowing.
    if (dayDiff > Integer.MAX_VALUE) {
      throw new QueryException(ErrorCode.ERR_OVERFLOW_UNDERFLOW_IN_DURATION,
                               "xs:dateTime subtraction yields a duration of %d days, exceeding Integer.MAX_VALUE",
                               dayDiff);
    }

    return new DTD(negative, (int) dayDiff, (byte) hours, (byte) minutes, micros);
  }

  /**
   * Convert a proleptic Gregorian (year, month, day) to a Julian Day Number.
   * Uses the Fliegel–Van Flandern algorithm. Valid for any date in the proleptic
   * Gregorian calendar.
   */
  private static long julianDayNumber(int year, int month, int day) {
    int a = (14 - month) / 12;
    long y = year + 4800L - a;
    int m = month + 12 * a - 3;
    return day + (153L * m + 2) / 5 + 365L * y + y / 4 - y / 100 + y / 400 - 32045L;
  }

  private static int fQuotient(int a, int low, int high) {
    return fQuotient(a - low, high - low);
  }

  private static int modulo(int a, int b) {
    return a - fQuotient(a, b) * b;
  }

  private static int fQuotient(int a, int b) {
    return a >= 0 ? a / b : a / b * b == a ? a / b : a / b - 1;
  }

  private static int modulo(int a, int low, int high) {
    return modulo(a - low, high - low) + low;
  }

  @Override
  public final int atomicCmpInternal(Atomic atomic) {
    return cmp((AbstractTimeInstant) atomic);
  }

  protected abstract AbstractTimeInstant create(short year, byte month, byte day, byte hours, byte minutes, int micros,
      DTD timezone);

  protected byte maxDayInMonth(int year, int month) {
    int m = month % 13;
    int y = year + month / 13;

    if (m == 2) {
      return y % 400 == 0 || y % 100 != 0 && y % 4 == 0 ? (byte) 29 : (byte) 28;
    } else if (m == 4 || m == 6 || m == 9 || m == 11) {
      return 30;
    } else {
      return 31;
    }
  }

  /**
   * Lexical year with xs:date/xs:dateTime zero padding to four digits; a negative (BCE) year
   * keeps its magnitude: "-0001", not just "-".
   */
  static String yearString(final int year) {
    final int absYear = Math.abs(year);
    final String pad;
    if (absYear < 10) {
      pad = "000";
    } else if (absYear < 100) {
      pad = "00";
    } else if (absYear < 1000) {
      pad = "0";
    } else {
      pad = "";
    }
    return (year < 0 ? "-" : "") + pad + absYear;
  }

  /**
   * Lexical fractional seconds for a micros remainder in (0, 1_000_000): six digits zero-padded
   * with trailing zeros stripped — e.g. 250000 -> "25", 123 -> "000123". No Formatter and no
   * regex; this sits on every sub-second temporal/duration stringValue().
   */
  static String fractionalSecondsString(int micros) {
    int width = 6;
    while (micros % 10 == 0) {
      micros /= 10;
      width--;
    }
    final char[] out = new char[width];
    for (int i = width - 1; i >= 0; i--) {
      out[i] = (char) ('0' + micros % 10);
      micros /= 10;
    }
    return new String(out);
  }

  private static boolean sameOffset(final DTD a, final DTD b) {
    return a == b || a != null && b != null && a.isNegative() == b.isNegative() && a.getDays() == b.getDays() && a
                                                                                                                  .getHours()
        == b.getHours() && a.getMinutes() == b.getMinutes() && a.getMicros() == b.getMicros();
  }

  protected String timezoneString() {
    DTD timezone = getTimezone();
    String tzTmp = "";
    if (timezone != null) {
      byte tzHours = timezone.getHours();
      String tzHTmp = (tzHours < 10 ? "0" : "") + tzHours;
      byte tzMinutes = timezone.getMinutes();
      String tzMinTmp = (tzMinutes < 10 ? "0" : "") + tzMinutes;
      tzTmp = tzHours == 0 && tzMinutes == 0 ? "Z" : (timezone.isNegative() ? "-" : "+") + tzHTmp + ":" + tzMinTmp;
    }
    return tzTmp;
  }

  @Override
  public AbstractTimeInstant canonicalize() {
    DTD timezone = getTimezone();
    if (timezone == null) {
      return this;
    }
    // Normalize to UTC through add for ANY offset — including UTC (0:00) and sub-hour offsets like
    // +00:30. The old shortcut returned `this` whenever the offset hours were 0, which (a) left
    // +00:30 unnormalized and (b) made a UTC value carry a differently-normalized synthetic date
    // than a non-UTC value for xs:time/xs:date comparisons, breaking eq/lt/gt. For an already-UTC
    // value this subtracts a zero offset (time unchanged) and just yields consistent fields.
    return add(!timezone.isNegative(), timezone, UTC_TIMEZONE);
  }

  @Override
  public final Atomic asType(Type type) throws QueryException {
    throw new QueryException(ErrorCode.BIT_DYN_RT_NOT_IMPLEMENTED_YET_ERROR);
  }

  @Override
  public final boolean booleanValue() throws QueryException {
    throw new QueryException(ErrorCode.ERR_INVALID_ARGUMENT_TYPE,
                             "Effective boolean value of '%s' is undefined.",
                             type());
  }
}
