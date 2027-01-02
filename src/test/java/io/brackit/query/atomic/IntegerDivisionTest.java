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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.jdm.Type;

/** F&amp;O 3.1 §4.2.5: integer division truncates the quotient; a quotient that is no integer is an error. */
public class IntegerDivisionTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    try {
      new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
      return out.toString();
    } catch (QueryException e) {
      return e.getCode().toString();
    }
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "7 idiv 0e0 | err:FOAR0001", "0e0 idiv 0 | err:FOAR0001",
      "xs:double('NaN') idiv 0 | err:FOAR0001", "xs:double('-INF') idiv 0 | err:FOAR0001",
      "7 idiv xs:float('0') | err:FOAR0001", "xs:double('NaN') idiv 1 | err:FOAR0002",
      "1 idiv xs:double('NaN') | err:FOAR0002", "xs:double('INF') idiv 2 | err:FOAR0002",
      "xs:double('INF') idiv xs:double('INF') | err:FOAR0002", "1e300 idiv 1e-300 | err:FOAR0002",
      "xs:float('INF') idiv 1 | err:FOAR0002" })
  public void quotientsThatAreNoInteger(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "-7 idiv 2e0 | -3", "7 idiv -2e0 | -3", "xs:float('-7') idiv 2 | -3",
      "-0.5e0 idiv 1 | 0", "3 idiv xs:double('-INF') | 0", "7.5 idiv 2e0 | 3", "-4e9 idiv 1 | -4000000000",
      "xs:float('-4e9') idiv 1 | -4000000000", "-1e20 idiv 1 | -100000000000000000000",
      "9223372036854775807e0 idiv 1 | 9223372036854775808", "-9223372036854775808e0 idiv 1 | -9223372036854775808",
      "2147483647.9e0 idiv 1 | 2147483647", "2147483648e0 idiv 1 | 2147483648", "-2147483648.9e0 idiv 1 | -2147483648",
      "-2147483649e0 idiv 1 | -2147483649" })
  public void quotientsAreTruncated(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @Test
  public void randomQuotientsAreExact() {
    final Random random = new Random(7);
    for (int i = 0; i < 20_000; i++) {
      final double a = (random.nextDouble() - 0.5) * Math.pow(2, random.nextInt(90));
      final double b = random.nextInt(4) == 0 ? 1 : (random.nextDouble() - 0.5) * Math.pow(2, random.nextInt(8));
      final BigDecimal expected = new BigDecimal(a / b).setScale(0, RoundingMode.DOWN);
      final Numeric quotient = new Dbl(a).idiv(new Dbl(b));
      assertEquals(0, expected.compareTo(quotient.decimalValue()), a + " idiv " + b + " = " + quotient);
      assertEquals(Type.INR, quotient.type().getPrimitiveBase(), a + " idiv " + b);
    }
  }

  /** Cost: most quotients need no more than an int. */
  @Test
  public void smallQuotientsAreInts() {
    assertInstanceOf(Int32.class, new Dbl(7.5e9).idiv(new Dbl(1e3)));
    assertInstanceOf(Int32.class, new Flt(-7.5f).idiv(new Flt(2)));
  }
}
