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

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;
import io.brackit.query.util.Whitespace;
import io.brackit.query.jdm.Type;

/**
 * @author Sebastian Baechle
 */
public class Int32 extends AbstractNumeric implements LonNumeric {
  public static final Int32 MIN_VALUE = new Int32(Integer.MIN_VALUE);

  public static final Int32 MAX_VALUE = new Int32(Integer.MAX_VALUE);

  public static final BigDecimal MIN_VALUE_AS_DECIMAL = new BigDecimal(Integer.MIN_VALUE);

  public static final BigDecimal MAX_VALUE_AS_DECIMAL = new BigDecimal(Integer.MAX_VALUE);

  public static final Int32 N_ONE = new Int32(-1);

  public static final Int32 ZERO = new Int32(0);

  public static final Int32 ONE = new Int32(1);

  private static final int CACHE_SIZE = 256;
  private static final Int32[] CACHE;

  static {
    CACHE = new Int32[CACHE_SIZE];
    for (int i = 0; i < CACHE_SIZE; i++) {
      CACHE[i] = new Int32(i);
    }
  }

  /** @deprecated Use {@link #cached(int)} instead for values beyond 20. */
  public static final Int32[] ZERO_TO_TWENTY = CACHE;

  /**
   * Return a cached Int32 for values 0..255, or a new instance otherwise.
   */
  public static Int32 cached(int v) {
    if (v >= 0 && v < CACHE_SIZE) {
      return CACHE[v];
    }
    return new Int32(v);
  }

  private final int v;

  private static class DInt32 extends Int32 {
    private final Type type;

    public DInt32(int v, Type type) {
      super(v);
      this.type = type;
    }

    @Override
    public Type type() {
      return this.type;
    }
  }

  public Int32(String v) throws QueryException {
    try {
      this.v = Integer.parseInt(v);
    } catch (Exception e) {
      throw new QueryException(e, ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
    }
  }

  public Int32(Integer v) {
    this.v = v;
  }

  public Int32(int v) {
    this.v = v;
  }

  public static IntNumeric parse(String str) throws QueryException {
    str = Whitespace.collapseTrimOnly(str);
    final int length = str.length();
    final char first = length > 0 ? str.charAt(0) : ' ';
    if (first == '-') {
      final long value = -digits(str, 1, length);
      return length >= 18
          ? new Int(new BigDecimal(str))
          : value >= Integer.MIN_VALUE ? new Int32((int) value) : new Int64(value);
    }
    final int start = first == '+' ? 1 : 0;
    final long value = digits(str, start, length);
    return length - start >= 18
        ? new Int(new BigDecimal(str))
        : value <= Integer.MAX_VALUE ? new Int32((int) value) : new Int64(value);
  }

  /**
   * The number that the digits stand for, which overflows if there are more than 18 of them. Integer.parseInt and
   * BigDecimal would accept the digits of every script, and the latter also a fraction and an exponent.
   */
  private static long digits(String str, int start, int length) {
    int i = start;
    long value = 0;
    do {
      final char c = i < length ? str.charAt(i) : ' ';
      if (c < '0' || c > '9') {
        throw notAnInteger(str);
      }
      value = value * 10 + (c - '0');
    } while (++i < length);
    return value;
  }

  private static QueryException notAnInteger(String str) {
    return new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Cannot cast %s to xs:integer", str);
  }

  @Override
  public Type type() {
    return Type.INR;
  }

  @Override
  public IntNumeric asIntNumeric() {
    return this;
  }

  @Override
  public Atomic asType(Type type) throws QueryException {
    return validate(Type.INR, new DInt32(v, type));
  }

  @Override
  public IntNumeric inc() {
    return ((v < 20) && (v > 0))
        ? ZERO_TO_TWENTY[v + 1]
        : (v != Integer.MAX_VALUE) ? new Int32(v + 1) : new Int64(((long) v) + 1);
  }

  @Override
  public boolean booleanValue() throws QueryException {
    return v != 0;
  }

  @Override
  public int cmp(Atomic other) throws QueryException {
    if (other instanceof Int32) {
      return Integer.compare(v, ((Int32) other).v);
    }
    if (other instanceof Numeric) {
      return -other.cmp(this);
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE,
                             "Cannot compare '%s' with '%s'",
                             type(),
                             other.type());
  }

  @Override
  public int atomicCmpInternal(Atomic other) {
    if (other instanceof Int32) {
      return Integer.compare(v, ((Int32) other).v);
    }
    return -((AbstractNumeric) other).atomicCmpInternal(this);
  }

  @Override
  public String stringValue() {
    return Integer.toString(v);
  }

  @Override
  public BigDecimal decimalValue() {
    return new BigDecimal(v);
  }

  @Override
  public BigDecimal integerValue() {
    return new BigDecimal(v);
  }

  @Override
  public double doubleValue() {
    return v;
  }

  @Override
  public float floatValue() {
    return v;
  }

  @Override
  public long longValue() {
    return v;
  }

  @Override
  public int intValue() {
    return v;
  }

  @Override
  public Numeric add(Numeric other) throws QueryException {
    if (other instanceof IntNumeric) {
      if (other instanceof LonNumeric) {
        if (other instanceof Int32) {
          return addInt(v, other.intValue());
        }
        return addLong(v, other.longValue());
      }
      return other.add(this);
    } else if (other instanceof DecNumeric) {
      return addBigDecimal(new BigDecimal(v), other.decimalValue(), true);
    } else if (other instanceof DblNumeric) {
      return addDouble(v, other.doubleValue());
    } else {
      return addFloat(v, other.floatValue());
    }
  }

  @Override
  public Numeric subtract(Numeric other) throws QueryException {
    if (other instanceof IntNumeric) {
      if (other instanceof LonNumeric) {
        if (other instanceof Int32) {
          return subtractInt(v, other.intValue());
        }
        return subtractLong(v, other.longValue());
      }
      return other.negate().add(this);
    } else if (other instanceof DecNumeric) {
      return subtractBigDecimal(new BigDecimal(v), other.decimalValue(), true);
    } else if (other instanceof DblNumeric) {
      return subtractDouble(v, other.doubleValue());
    } else {
      return subtractFloat(v, other.floatValue());
    }
  }

  @Override
  public Numeric multiply(Numeric other) throws QueryException {
    if (other instanceof IntNumeric) {
      if (other instanceof LonNumeric) {
        if (other instanceof Int32) {
          return multiplyInt(v, other.intValue());
        }
        return multiplyLong(v, other.longValue());
      }
      return other.multiply(this);
    } else if (other instanceof DecNumeric) {
      return multiplyBigDecimal(new BigDecimal(v), other.decimalValue(), true);
    } else if (other instanceof DblNumeric) {
      return multiplyDouble(v, other.doubleValue());
    } else {
      return multiplyFloat(v, other.floatValue());
    }
  }

  @Override
  public Numeric div(Numeric other) throws QueryException {
    if (other instanceof IntNumeric) {
      if (other instanceof LonNumeric) {
        if (other instanceof Int32) {
          return divideInt(v, other.intValue());
        }
        return divideLong(v, other.longValue());
      }
      // bare Int (IntNumeric but not LonNumeric): integer-valued, route through the decimal path
      return divideBigDecimal(new BigDecimal(v), other.decimalValue(), false);
    } else if (other instanceof DecNumeric) {
      return divideBigDecimal(new BigDecimal(v), other.decimalValue(), false);
    } else if (other instanceof DblNumeric) {
      return divideDouble(v, other.doubleValue());
    } else {
      return divideFloat(v, other.floatValue());
    }
  }

  @Override
  public Numeric idiv(Numeric other) throws QueryException {
    if (other instanceof IntNumeric) {
      if (other instanceof LonNumeric) {
        if (other instanceof Int32) {
          return idivideInt(v, other.intValue());
        }
        return idivideLong(v, other.longValue());
      }
      // bare Int (IntNumeric but not LonNumeric): integer-valued, route through the decimal path
      return idivideBigDecimal(new BigDecimal(v), other.decimalValue());
    } else if (other instanceof DecNumeric) {
      return idivideBigDecimal(new BigDecimal(v), other.decimalValue());
    } else if (other instanceof DblNumeric) {
      return idivideDouble(v, other.doubleValue());
    } else {
      return idivideFloat(v, other.floatValue());
    }
  }

  @Override
  public Numeric mod(Numeric other) throws QueryException {
    if (other instanceof IntNumeric) {
      if (other instanceof LonNumeric) {
        if (other instanceof Int32) {
          return modInt(v, other.intValue());
        }
        return modLong(v, other.longValue());
      }
      // bare Int (IntNumeric but not LonNumeric): integer-valued, integer remainder
      return modBigDecimal(new BigDecimal(v), other.decimalValue(), false);
    } else if (other instanceof DecNumeric) {
      return modBigDecimal(new BigDecimal(v), other.decimalValue(), true);
    } else if (other instanceof DblNumeric) {
      return modDouble(v, other.doubleValue());
    } else {
      return modFloat(v, other.floatValue());
    }
  }

  @Override
  public Numeric negate() throws QueryException {
    return (v != Integer.MIN_VALUE) ? new Int32(-v) : new Int64(-(long) v);
  }

  @Override
  public Numeric round() throws QueryException {
    return this;
  }

  @Override
  public Numeric abs() throws QueryException {
    return (v >= 0) ? this : (v != Integer.MIN_VALUE) ? new Int32(-v) : new Int(-(long) v);
  }

  @Override
  public Numeric ceiling() throws QueryException {
    return this;
  }

  @Override
  public Numeric floor() throws QueryException {
    return this;
  }

  @Override
  public Numeric roundHalfToEven(int precision) throws QueryException {
    return roundHalfToEven(this, precision);
  }
}
