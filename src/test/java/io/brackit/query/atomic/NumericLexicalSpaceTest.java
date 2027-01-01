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

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.ErrorCode;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Strings as numbers: the lexical spaces of XML Schema 1.0 Part 2, §3.2.3 (decimal), §3.2.4 (float), §3.2.5 (double)
 * and §3.3.13 (integer), not the ones of Java. F&amp;O 3.1 §19.2: whitespace around the value is removed, anything else
 * is FORG0001.
 */
public class NumericLexicalSpaceTest {
  private static final Pattern DECIMAL = Pattern.compile("[+-]?([0-9]+(\\.[0-9]*)?|\\.[0-9]+)");

  private static final Pattern DOUBLE = Pattern.compile("(" + DECIMAL + "([eE][+-]?[0-9]+)?)|-?INF|NaN");

  private static final Pattern INTEGER = Pattern.compile("[+-]?[0-9]+");

  private static final List<Function<String, Atomic>> DOUBLES = List.of(Dbl::parse, Dbl::new, Flt::parse, Flt::new);

  @ParameterizedTest
  @ValueSource(strings = { "1d", "1D", "1f", "1F", "1.5d", "1e3f", "-1d", "1.d", ".5f", "0x1p3", "0X1P3", "-0x1p3",
      "+0x1.8p1", "0x10p0", "0x.8p1", "Infinity", "-Infinity", "+Infinity", "+INF", "+NaN", "-NaN", "--INF", "inf",
      "nan", "INFINITY", "INF1", "", " ", "-", "+", ".", "-.", "e", "e5", "1e", "1e+", "1e5.0", "1 2", "1_0", "1,5",
      "+-1", "\u0663", "1\u0663", "1\u00a0", "1\u0001", "1e3 5", " 0x1p3 ", " 1d " })
  public void spellingsOfJavaAreNoDoubles(String text) {
    for (Function<String, Atomic> type : DOUBLES) {
      QueryException e = assertThrows(QueryException.class, () -> type.apply(text), text);
      assertEquals(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, e.getCode(), text);
    }
  }

  @Test
  public void spellingsOfTheSchema() {
    for (Function<String, Atomic> type : DOUBLES) {
      for (String space : new String[] { "", " ", "\t\r\n " }) {
        assertEquals(new Dbl(Double.POSITIVE_INFINITY), type.apply(space + "INF" + space));
        assertEquals(new Dbl(Double.NEGATIVE_INFINITY), type.apply(space + "-INF" + space));
        assertEquals(new Dbl(Double.NaN), type.apply(space + "NaN" + space));
        for (String one : new String[] { "1", "+1", "1.", "1.0", "01", "0.1e1", ".1E+1", "10e-1", "+10.e-1", "1e0" }) {
          assertEquals(new Dbl(1), type.apply(space + one + space), one);
          assertEquals(new Dbl(-1), type.apply(space + "-" + one.replace("+1", "1") + space), one);
        }
      }
      assertEquals("-0", type.apply("-0").stringValue());
      assertEquals("0", type.apply("0").stringValue());
      assertEquals(new Dbl(Double.POSITIVE_INFINITY), type.apply("1e400"));
    }
  }

  /** In a query: constructor, cast, castable, fn:number and the conversion of untyped data in a comparison. */
  @Test
  public void everyConversionFollowsTheSchema() {
    for (String text : new String[] { "1d", "0x1p3", "Infinity", "+INF" }) {
      for (String query : new String[] { "xs:double('%')", "xs:float('%')", "'%' cast as xs:double", "<a>%</a> = 1",
          "xs:untypedAtomic('%') + 1", "sum(<a>%</a>)" }) {
        QueryException e = assertThrows(QueryException.class, () -> result(query.replace("%", text)), query);
        assertEquals("FORG0001", e.getCode().getLocalName(), query);
      }
      assertEquals("false", result("'%' castable as xs:double".replace("%", text)));
      assertEquals("false", result("'%' castable as xs:float".replace("%", text)));
      assertEquals("NaN", result("number('%')".replace("%", text)));
    }
  }

  private static String result(String query) {
    return ((Atomic) new Query(query).evaluate(new BrackitQueryContext())).stringValue();
  }

  @ParameterizedTest
  @ValueSource(strings = { "\u0663", "1\u0663", "\u06639999999999999999999", "+-1", "-+1", "++1", "--1", "", " ", "+",
      "-", "1 1", "1.0", "1.", "1e3", "1E+00000000000000001", "1.000000000000000000", "0x10", "1L", "1_0", "1/", "1:",
      "11111111111111111111x" })
  public void spellingsOfJavaAreNoIntegers(String text) {
    QueryException e = assertThrows(QueryException.class, () -> Int32.parse(text), text);
    assertEquals(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, e.getCode(), text);
  }

  @ParameterizedTest
  @ValueSource(strings = { "\u0663", "1.\u0663", "+-1", "", " ", ".", "+", "-.", "1e3", "1E3", "1.5.2", "1,5", "INF",
      "NaN", "1d", "0x1", "1/2", "1:2" })
  public void spellingsOfJavaAreNoDecimals(String text) {
    QueryException e = assertThrows(QueryException.class, () -> new Dec(text), text);
    assertEquals(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, e.getCode(), text);
  }

  /** The class of an integer depends on its size only. */
  @ParameterizedTest
  @CsvSource({ "0, Int32", "-0, Int32", "+7, Int32", "-7, Int32", "007, Int32", "99999999, Int32", "2147483647, Int32",
      "-2147483648, Int32", "2147483648, Int64", "-2147483649, Int64", "99999999999999999, Int64",
      "+99999999999999999, Int64", "-9999999999999999, Int64", "-99999999999999999, Int", "100000000000000000, Int",
      "+100000000000000000, Int", "9223372036854775808, Int", "-99999999999999999999999, Int" })
  public void integersOfEverySize(String text, String type) {
    IntNumeric value = Int32.parse(" " + text + "\n");
    assertEquals(new BigDecimal(text), value.decimalValue());
    assertEquals(type, value.getClass().getSimpleName());
    assertEquals(value.stringValue(), new Dec(text).stringValue());
  }

  /** Random strings of the characters that occur in the numerals of Java and XML Schema, against the grammar. */
  @Test
  public void theGrammarOfTheSchemaDecides() {
    Random random = new Random(20270104);
    String[] parts = { "0", "1", "9", "0", "5", ".", "e", "E", "+", "-", "d", "f", "x", "p", "INF", "NaN", "Infinity",
        "\u0663", "0x1p", "12", " ", "/", ":", "\u0000" };
    int valid = 0;
    for (int run = 0; run < 200_000; run++) {
      StringBuilder buffer = new StringBuilder();
      int usable = random.nextInt(3) == 0 ? parts.length : 10;
      for (int i = 0, length = 1 + random.nextInt(8); i < length; i++) {
        buffer.append(parts[random.nextInt(usable)]);
      }
      String text = buffer.toString();
      String trimmed = text.strip();
      for (Function<String, Atomic> type : DOUBLES) {
        assertEquals(DOUBLE.matcher(trimmed).matches(), accepts(type, text), text);
      }
      assertEquals(DECIMAL.matcher(trimmed).matches(), accepts(Dec::new, text), text);
      assertEquals(INTEGER.matcher(trimmed).matches(), accepts(Int32::parse, text), text);
      if (DECIMAL.matcher(trimmed).matches()) {
        valid++;
        assertEquals(Double.parseDouble(trimmed), ((Numeric) Dbl.parse(text)).doubleValue(), text);
        assertEquals(Float.parseFloat(trimmed), ((Numeric) Flt.parse(text)).floatValue(), text);
        assertEquals(0, new BigDecimal(trimmed).compareTo(new Dec(text).decimalValue()), text);
      }
    }
    assertEquals(true, valid > 10_000, "valid: " + valid);
  }

  private static boolean accepts(Function<String, Atomic> type, String text) {
    try {
      type.apply(text);
      return true;
    } catch (QueryException e) {
      assertEquals(ErrorCode.ERR_INVALID_VALUE_FOR_CAST, e.getCode(), text);
      return false;
    }
  }
}
