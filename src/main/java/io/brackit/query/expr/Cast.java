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
package io.brackit.query.expr;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.util.regex.Pattern;

import io.brackit.query.module.StaticContext;
import io.brackit.query.util.Whitespace;
import io.brackit.query.ErrorCode;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.Tuple;
import io.brackit.query.atomic.AnyURI;
import io.brackit.query.atomic.Atomic;
import io.brackit.query.atomic.B64;
import io.brackit.query.atomic.Bool;
import io.brackit.query.atomic.DTD;
import io.brackit.query.atomic.Date;
import io.brackit.query.atomic.DateTime;
import io.brackit.query.atomic.Dbl;
import io.brackit.query.atomic.Dec;
import io.brackit.query.atomic.Dur;
import io.brackit.query.atomic.Flt;
import io.brackit.query.atomic.GDay;
import io.brackit.query.atomic.GMD;
import io.brackit.query.atomic.GMon;
import io.brackit.query.atomic.GYE;
import io.brackit.query.atomic.GYM;
import io.brackit.query.atomic.Hex;
import io.brackit.query.atomic.Int;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.Int64;
import io.brackit.query.atomic.IntNumeric;
import io.brackit.query.atomic.Numeric;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.atomic.Time;
import io.brackit.query.atomic.TimeInstant;
import io.brackit.query.atomic.Una;
import io.brackit.query.atomic.YMD;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.Type;
import io.brackit.query.jdm.XMLChar;

/**
 * @author Sebastian Baechle
 */
public class Cast implements Expr {
  private static final Pattern LANGUAGE = Pattern.compile("[a-zA-Z]{1,8}+(-[a-zA-Z0-9]{1,8}+)*+");

  private final StaticContext sctx;
  private final Expr expr;
  private final Type target;
  private final boolean allowEmptySequence;

  public Cast(StaticContext sctx, Expr expr, Type targetType, boolean allowEmptySequence) {
    this.sctx = sctx;
    this.expr = expr;
    this.target = targetType;
    this.allowEmptySequence = allowEmptySequence;
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
    Item item = expr.evaluateToItem(ctx, tuple);
    return cast(sctx, item, target, allowEmptySequence);
  }

  @Override
  public Sequence evaluate(QueryContext ctx, Tuple tuple) {
    return evaluateToItem(ctx, tuple);
  }

  public static Atomic cast(StaticContext sctx, Item item, Type target, boolean allowEmptySequence) {
    // See XQuery 1.0: 3.12.3 Cast
    if (item == null) {
      if (allowEmptySequence) {
        return null;
      } else {
        throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
      }
    }
    if (!target.isAtomic()) {
      throw new QueryException(ErrorCode.ERR_UNKNOWN_ATOMIC_SCHEMA_TYPE, "Cannot cast to non-atomic type %s", target);
    }

    Atomic atomic = item.atomize();
    Type source = atomic.type();

    if (target == Type.ANA) {
      // identity cast
      // (diagonal in casting matrix)
      return atomic;
    }

    if (target.isCastPrimitive()) {
      return toPrimitive(sctx, atomic, source, target);
    } else {
      return toDerived(sctx, atomic, source, target);
    }
  }

  public static Atomic cast(StaticContext sctx, Atomic atomic, Type target) {
    // See XQuery 1.0: 3.12.3 Cast
    if (!target.isAtomic()) {
      throw new QueryException(ErrorCode.ERR_UNKNOWN_ATOMIC_SCHEMA_TYPE, "Cannot cast to non-atomic type %s", target);
    }
    Type source = atomic.type();

    if (source == target || target == Type.ANA) {
      // identity cast
      // (diagonal in casting matrix)
      return atomic;
    }

    if (target.isCastPrimitive()) {
      return toPrimitive(sctx, atomic, source, target);
    } else {
      return toDerived(sctx, atomic, source, target);
    }
  }

  private static Atomic toDerived(StaticContext sctx, Atomic atomic, Type source, Type target) {
    if (source.instanceOf(target)) {
      // source is a real subtype of target
      return atomic.asType(target);
    }

    Type sourceBase = source.getPrimitiveBase();
    Type targetBase = target.getPrimitiveBase();

    if (sourceBase != targetBase) {
      // source and target do not have the same
      // primitive base type
      // See XQuery 1.0: 17.5 Casting across the type hierarchy
      Atomic temp = toPrimitive(sctx, atomic, source, sourceBase);

      atomic = castPrimitiveToPrimitive(sctx, temp, sourceBase, targetBase);
    }

    // See XQuery 1.0: 17.4 Casting within a branch of the type hierarchy
    // Perform the actual downcast
    if (targetBase == Type.STR) {
      return new Str(toStringType(atomic.stringValue(), target)).asType(target);
    }

    // Return a properly typed copy of the base type
    return atomic.asType(target);
  }

  /** XML Schema 1.1 Part 2 §3.4: the value with the whitespace of the type, which has to be in its lexical space. */
  private static String toStringType(String value, Type target) {
    if (target == Type.NSTR) {
      return Whitespace.replace(value);
    }
    final String collapsed = Whitespace.collapse(value);
    final boolean valid;
    if (target.instanceOf(Type.NCN)) {
      valid = XMLChar.isNCName(collapsed);
    } else if (target == Type.NAM) {
      valid = XMLChar.isName(collapsed);
    } else if (target == Type.NMTS) {
      valid = XMLChar.isNmtoken(collapsed);
    } else {
      valid = target != Type.LAN || LANGUAGE.matcher(collapsed).matches();
    }
    if (!valid) {
      throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Cannot cast '%s' to %s", value, target);
    }
    return collapsed;
  }

  private static Atomic toPrimitive(StaticContext sctx, Atomic atomic, Type source, Type target) {
    if (source.isCastPrimitive()) {
      return castPrimitiveToPrimitive(sctx, atomic, source, target);
    } else if (source.instanceOf(target)) {
      // source is a real subtype of target
      return atomic.asType(target);
    } else {
      // See XQuery 1.0: 17.5 Casting across the type hierarchy
      Type sourceBase = source.getPrimitiveBase();

      if (sourceBase == null) {
        throw new QueryException(ErrorCode.BIT_DYN_RT_ILLEGAL_STATE_ERROR,
                                 "Tried to cast %s to %s but did not find primitive base type",
                                 source,
                                 target);
      }

      Atomic temp = toPrimitive(sctx, atomic, source, sourceBase);
      // target is primitive and has not pattern facets.
      // No need to check any
      return castPrimitiveToPrimitive(sctx, temp, sourceBase, target);
    }
  }

  /*
   * // See XQuery 1.0: 17.1 Casting from primitive types to primitive types
   */
  private static Atomic castPrimitiveToPrimitive(StaticContext sctx, Atomic atomic, Type source, Type target) {
    // Compare with columns in cast
    if (target == Type.UNA) {
      return new Una(atomic.stringValue());
    } else if (target == Type.STR) {
      return new Str(atomic.stringValue());
    } else if (target.isNumeric()) {
      // use numeric indicator to short-circuit
      // if-else cascade
      if (target == Type.DBL) {
        return primitiveToDbl(atomic, source, target);
      } else if (target == Type.INR) {
        return primitiveToInt(atomic, source, target);
      } else if (target == Type.DEC) {
        return primitiveToDec(atomic, source, target);
      } else if (target == Type.FLO) {
        return primitiveToFlt(atomic, source, target);
      } else {
        throw new QueryException(ErrorCode.BIT_DYN_RT_ILLEGAL_STATE_ERROR,
                                 "Unexpected numeric primitive target type: %s",
                                 target);
      }
    } else if (target.isDuration()) {
      // use duration indicator to
      // short-circuit if-else cascade
      if (target == Type.DUR) {
        return primitiveToDur(atomic, source, target);
      } else if (target == Type.DTD) {
        return primitiveToDTDur(atomic, source, target);
      } else if (target == Type.YMD) {
        return primitiveToYMDur(atomic, source, target);
      } else {
        throw new QueryException(ErrorCode.BIT_DYN_RT_ILLEGAL_STATE_ERROR,
                                 "Unexpected primitive duration target type: %s",
                                 target);
      }
    } else if (target.isTimeInstance()) {
      // use dateTime indicator to
      // short-circuit if-else cascade
      if (target == Type.DATI) {
        return primitiveToDateTime(atomic, source, target);
      } else if (target == Type.DATE) {
        return primitiveToDate(atomic, source, target);
      } else if (target == Type.TIME) {
        return primitiveToTime(atomic, source, target);
      }
      if (target == Type.GDAY) {
        return primitiveToGDay(atomic, source, target);
      } else if (target == Type.GMD) {
        return primitiveToGMD(atomic, source, target);
      } else if (target == Type.GMON) {
        return primitiveToGMon(atomic, source, target);
      } else if (target == Type.GYE) {
        return primitiveToGYE(atomic, source, target);
      } else if (target == Type.GYM) {
        return primitiveToGYM(atomic, source, target);
      } else {
        throw new QueryException(ErrorCode.BIT_DYN_RT_ILLEGAL_STATE_ERROR,
                                 "Unexpected primitive date/time target type: %s",
                                 target);
      }
    } else if (target == Type.BOOL) {
      return primitiveToBool(atomic, source, target);
    } else if (target == Type.B64) {
      return primitiveToB64(atomic, source, target);
    } else if (target == Type.HEX) {
      return primitiveToHex(atomic, source, target);
    } else if (target == Type.AURI) {
      return primitiveToAnyURI(atomic, source, target);
    } else if (target == Type.QNM) {
      // Implementation note:
      // According to
      // "XQuery 1.0: 17.1.1 Casting from xs:string and xs:untypedAtomic"
      // it is legal to cast an xs:string _literal_ to a xs:QName. This is
      // not reflected here
      // and must be reflected by a direct compilation to an xs:QName
      // literal.
      if (source.instanceOf(Type.QNM)) {
        return atomic;
      } else if (source.instanceOf(Type.NOT)) {
        return new QNm(atomic.stringValue());
      } else if (sctx == null || source != Type.STR && source != Type.UNA) {
        // a prefix has no meaning without the namespaces of the expression
        throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
      } else {
        // The 2-arg constructor SPLITS "prefix:local" (the 1-arg one stores the whole string as
        // the local name and normalizes the prefix to "", so EVERY string cast — prefixed or not —
        // previously fell into prefix resolution with '' and died with XQDY0074).
        final String name = Whitespace.collapseTrimOnly(atomic.stringValue());
        if (!XMLChar.isQName(name)) {
          throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Cannot cast '%s' to xs:QName", atomic);
        }
        final QNm qnm = new QNm(null, name);
        if (!qnm.getPrefix().isEmpty()) {
          String uri = sctx.getNamespaces().resolve(qnm.getPrefix());
          if (uri == null) {
            throw new QueryException(ErrorCode.ERR_NO_NAMESPACE_FOR_PREFIX,
                                     "Statically unknown namespace prefix: '%s'",
                                     qnm.getPrefix());
          }
          // Keep the lexical prefix — it is part of the xs:QName value (used on re-serialization).
          return new QNm(uri, qnm.getPrefix(), qnm.getLocalName());
        } else {
          // No prefix: the QName is in the default element namespace (or none).
          String uri = sctx.getNamespaces().getDefaultElementNamespace();
          if (uri == null || uri.isEmpty()) {
            return qnm;
          } else {
            return new QNm(uri, null, qnm.getLocalName());
          }
        }
      }
    } else if (target == Type.NULL) {
      if (source == target) {
        return atomic;
      }
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
    } else if (target == Type.NOT || target == Type.ANA) {
      throw new QueryException(ErrorCode.ERR_ILLEGAL_CAST_TARGET_TYPE, "Cast to %s is not allowed", target);
    } else {
      throw new QueryException(ErrorCode.BIT_DYN_RT_ILLEGAL_STATE_ERROR,
                               "Unexpected primitive target type: %s",
                               target);
    }
  }

  private static Atomic primitiveToGDay(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new GDay(atomic.stringValue());
    }
    if (source == Type.DATI || source == Type.DATE) {
      TimeInstant ti = (TimeInstant) atomic;
      return new GDay(ti.getDay(), ti.getTimezone());
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToGMD(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new GMD(atomic.stringValue());
    }
    if (source == Type.DATI || source == Type.DATE) {
      TimeInstant ti = (TimeInstant) atomic;
      return new GMD(ti.getMonth(), ti.getDay(), ti.getTimezone());
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToGMon(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new GMon(atomic.stringValue());
    }
    if (source == Type.DATI || source == Type.DATE) {
      TimeInstant ti = (TimeInstant) atomic;
      return new GMon(ti.getMonth(), ti.getTimezone());
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToGYM(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new GYM(atomic.stringValue());
    }
    if (source == Type.DATI || source == Type.DATE) {
      TimeInstant ti = (TimeInstant) atomic;
      return new GYM(ti.getYear(), ti.getMonth(), ti.getTimezone());
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToGYE(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new GYE(atomic.stringValue());
    }
    if (source == Type.DATI || source == Type.DATE) {
      TimeInstant ti = (TimeInstant) atomic;
      return new GYE(ti.getYear(), ti.getTimezone());
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToDateTime(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new DateTime(atomic.stringValue());
    }
    if (source == Type.DATE) {
      Date d = (Date) atomic;
      return new DateTime(d.getYear(), d.getMonth(), d.getDay(), (byte) 0, (byte) 0, (byte) 0, d.getTimezone());
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToDate(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new Date(atomic.stringValue());
    }
    if (source == Type.DATI) {
      return new Date((DateTime) atomic);
    }
    if (source == target) {
      return atomic;
    }

    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToTime(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new Time(atomic.stringValue());
    }
    if (source == Type.DATI) {
      return new Time((DateTime) atomic);
    }
    if (source == target) {
      return atomic;
    }

    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToDur(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new Dur(atomic.stringValue());
    } else if (source == Type.YMD) {
      YMD ymd = (YMD) atomic;
      return new Dur(ymd.isNegative(), ymd.getYears(), ymd.getMonths(), 0, (byte) 0, (byte) 0, 0);
    } else if (source == Type.DTD) {
      DTD dtd = (DTD) atomic;
      return new Dur(dtd.isNegative(),
                     (short) 0,
                     (byte) 0,
                     dtd.getDays(),
                     dtd.getHours(),
                     dtd.getMinutes(),
                     dtd.getMicros());
    } else if (source == target) {
      return atomic;
    }

    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToYMDur(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new YMD(atomic.stringValue());
    } else if (source == Type.DUR) {
      Dur dur = (Dur) atomic;
      return new YMD(dur.isNegative(), dur.getYears(), dur.getMonths());
    } else if (source == Type.DTD) {
      DTD dtd = (DTD) atomic;
      return new YMD(dtd.isNegative(), (short) 0, (byte) 0);
    } else if (source == target) {
      return atomic;
    }

    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToDTDur(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new DTD(atomic.stringValue());
    }
    if (source == Type.DUR) {
      Dur dur = (Dur) atomic;
      return new DTD(dur.isNegative(), dur.getDays(), dur.getHours(), dur.getMinutes(), dur.getMicros());
    } else if (source == Type.YMD) {
      YMD ymd = (YMD) atomic;
      return new DTD(ymd.isNegative(), 0, (byte) 0, (byte) 0, 0);
    } else if (source == target) {
      return atomic;
    }

    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToDbl(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR || source == Type.DEC || source == Type.INR) {
      return Dbl.parse(atomic.stringValue());
    }
    if (source == Type.FLO) {
      return new Dbl(((Numeric) atomic).floatValue());
    }
    if (source == Type.BOOL) {
      return new Dbl(((Bool) atomic).bool ? 1d : 0d);
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToFlt(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR || source == Type.DEC || source == Type.INR) {
      return Flt.parse(atomic.stringValue());
    }
    if (source == Type.DBL) {
      return new Flt(((Numeric) atomic).floatValue());
    }
    if (source == Type.BOOL) {
      return new Flt(((Bool) atomic).bool ? 1f : 0f);
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  // new BigDecimal(double/float) is INTENTIONAL: xs:decimal gets the EXACT binary value of the source (valueOf would substitute the shortest decimal approximation).
  @SuppressWarnings("java:S2111")
  private static Atomic primitiveToDec(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new Dec(atomic.stringValue());
    }
    if (source == Type.DBL) {
      double dv = ((Numeric) atomic).doubleValue();
      if (Double.isNaN(dv) || Double.isInfinite(dv)) {
        throw new QueryException(ErrorCode.ERR_INVALID_LEXICAL_VALUE);
      }
      return new Dec(new BigDecimal(dv));
    }
    if (source == Type.FLO) {
      float fv = ((Numeric) atomic).floatValue();
      if (Float.isNaN(fv) || Float.isInfinite(fv)) {
        throw new QueryException(ErrorCode.ERR_INVALID_LEXICAL_VALUE);
      }
      return new Dec(new BigDecimal(fv));
    }
    if (source == Type.INR) {
      return atomic.asType(Type.DEC);
    }
    if (source == Type.BOOL) {
      return new Dec(((Bool) atomic).bool ? BigDecimal.ONE : BigDecimal.ZERO);
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToInt(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return Int32.parse(atomic.stringValue());
    }
    if (source == Type.DBL || source == Type.FLO) {
      double d = ((Numeric) atomic).doubleValue();
      if (Double.isNaN(d) || Double.isInfinite(d)) {
        throw new QueryException(ErrorCode.ERR_INVALID_LEXICAL_VALUE);
      }
      return asInteger(d);
    }
    if (source == Type.DEC) {
      return asInt(((Numeric) atomic).decimalValue());
    }
    if (source == Type.BOOL) {
      return ((Bool) atomic).bool ? Int32.ONE : Int32.ZERO;
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToBool(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      String s = Whitespace.collapseTrimOnly(atomic.stringValue());
      if ("true".equals(s) || "1".equals(s)) {
        return Bool.TRUE;
      } else if ("false".equals(s) || "0".equals(s)) {
        return Bool.FALSE;
      } else {
        throw new QueryException(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, "Illegal cast from %s to %s", source, target);
      }
    }
    if (source.isNumeric()) {
      double d = ((Numeric) atomic).doubleValue();
      // NaN and 0 (and -0) are false; `d == Double.NaN` is ALWAYS false, so NaN used to cast to
      // true (F&O: xs:boolean(NaN) is false).
      return (Double.isNaN(d) || d == 0) ? Bool.FALSE : Bool.TRUE;
    }
    if (source == target) {
      return atomic;
    }
    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToAnyURI(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new AnyURI(atomic.stringValue());
    }
    if (source == target) {
      return atomic;
    }

    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToHex(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new Hex(atomic.stringValue());
    }
    if (source == Type.B64) {
      return new Hex(((B64) atomic).getBytes());
    }
    if (source == target) {
      return atomic;
    }

    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  private static Atomic primitiveToB64(Atomic atomic, Type source, Type target) {
    if (source == Type.UNA || source == Type.STR) {
      return new B64(atomic.stringValue());
    }
    if (source == Type.HEX) {
      return new B64(((Hex) atomic).getBytes());
    }
    if (source == target) {
      return atomic;
    }

    throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Illegal cast from %s to %s", source, target);
  }

  public static IntNumeric asInt(BigDecimal d) {
    if (d.scale() != 0) {
      d = d.setScale(0, RoundingMode.DOWN);
    }
    if (d.compareTo(Int32.MAX_VALUE_AS_DECIMAL) <= 0 && d.compareTo(Int32.MIN_VALUE_AS_DECIMAL) >= 0) {
      return new Int32(d.intValue());
    } else if (d.compareTo(Int64.MAX_VALUE_AS_DECIMAL) <= 0 && d.compareTo(Int64.MIN_VALUE_AS_DECIMAL) >= 0) {
      return new Int64(d.longValue());
    } else {
      return new Int(d);
    }
  }

  // new BigDecimal(double) is INTENTIONAL: beyond long range the exact binary expansion is the spec-correct integer (valueOf's shortest-representation differs, e.g. for 1e30).
  @SuppressWarnings("java:S2111")
  public static IntNumeric asInteger(double d) {
    if (Double.isNaN(d) || Double.isInfinite(d)) { // `d == Double.NaN` is ALWAYS false
      throw new QueryException(ErrorCode.ERR_INVALID_LEXICAL_VALUE);
    }
    if (d <= Integer.MAX_VALUE && d >= Integer.MIN_VALUE) {
      return new Int32((int) d);
    }
    // Conjunction (not disjunction): a double outside long range must fall through to the
    // arbitrary-precision BigInteger path. With a disjunction the condition was always true and
    // xs:integer(1e30) silently SATURATED at Long.MAX_VALUE.
    if (d <= Long.MAX_VALUE && d >= Long.MIN_VALUE) {
      return new Int64((long) d);
    }
    return new Int(new java.math.BigDecimal(d)); // arbitrary precision; Int(BigDecimal) floors
  }

  @Override
  public boolean isUpdating() {
    return expr.isUpdating();
  }

  @Override
  public boolean isVacuous() {
    return false;
  }
}
