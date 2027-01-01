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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/**
 * F&amp;O 3.1 §19.1 and XQuery 3.1 §3.7.2: casts that the casting table excludes are type errors, also in comparisons.
 */
public class CastOfNullAndNamesTest {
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
  @CsvSource(delimiter = '|', value = { "xs:int(null) | err:XPTY0004", "xs:integer(null) | err:XPTY0004",
      "null cast as xs:boolean | err:XPTY0004", "xs:ID(null) | null", "xs:token(null) | null", "xs:string(null) | null",
      "xs:QName(null) | err:XPTY0004" })
  public void castsOfNull(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "xs:QName(1) | err:XPTY0004", "xs:QName(xs:time('01:00:00')) | err:XPTY0004",
      "xs:QName(xs:anyURI('a')) | err:XPTY0004", "xs:QName('a') | a", "xs:QName(xs:token('a')) | a",
      "xs:QName(<a>x</a>) | x", "xs:QName(xs:QName('a')) | a" })
  public void castsToNames(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "<a>null</a> = null | false", "null = <a>null</a> | false",
      "null != <a>1</a> | true", "null < <a>1</a> | true", "<a>1</a> < null | false", "<a/> <= null | false",
      "<a>1</a> > null | true", "<a>1</a> = 1 | true", "true() = <a>true</a> | true", "<a>true</a> = true() | true",
      "<a>2020-01-01</a> = xs:date('2020-01-01') | true", "<a>x</a> = <b>x</b> | true", "<a>x</a> = 'x' | true" })
  public void untypedValuesAndNull(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "<a>x</a> = xs:QName('x') | err:XPTY0004",
      "xs:QName('x') = <a>x</a> | err:XPTY0004", "xs:QName('x') = xs:QName('x') | true" })
  public void untypedValuesAndNames(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
