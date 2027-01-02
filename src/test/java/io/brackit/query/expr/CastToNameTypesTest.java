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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/**
 * XQuery 3.1 §19 and XML Schema 1.1 Part 2 §3.4: a string is cast to a type of names only if it is in the lexical space
 * of the type.
 */
public class CastToNameTypesTest {
  @Test
  void languageSubtagsDoNotExhaustTheStack() {
    // XML Schema Part 2 §3.3.3 allows any number of one-to-eight-character subtags.
    String language = "en" + "-abcdefgh".repeat(10000);
    assertEquals("90002", run("string-length(xs:language('" + language + "'))"));
    assertEquals("false", run("'" + language + "-' castable as xs:language"));
    assertEquals("err:FORG0001", run("xs:language('" + language + "9')"));
  }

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
  @CsvSource(delimiter = '|', value = { "xs:QName('') | err:FORG0001", "xs:QName('1a') | err:FORG0001",
      "xs:QName('a b') | err:FORG0001", "xs:QName('a:') | err:FORG0001", "xs:QName(':a') | err:FORG0001",
      "xs:QName('xs:a:b') | err:FORG0001", "xs:QName('xs:1a') | err:FORG0001", "xs:QName('nope:a') | err:FONS0004",
      "'' castable as xs:QName | false", "'nope:a' castable as xs:QName | false",
      "<e/> cast as xs:QName | err:FORG0001", "xs:QName(' a ') | a", "xs:QName('xs:a.b') | xs:a.b",
      "error(xs:QName('')) | err:FORG0001", "error(()) | err:FOER0000" })
  public void namesWithAPrefix(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "xs:NCName('') | err:FORG0001", "xs:NCName('a:b') | err:FORG0001",
      "xs:NCName('a.b') | a.b", "'a b' castable as xs:NCName | false", "<a> x </a> cast as xs:NCName | x",
      "xs:ID('') | err:FORG0001", "xs:ID(1) | err:FORG0001", "xs:ID(true()) | true",
      "xs:ID(xs:token('a b')) | err:FORG0001", "xs:ID(xs:NCName('a')) instance of xs:ID | true", "xs:IDREF(' a ') | a",
      "xs:ENTITY('a:b') | err:FORG0001", "xs:Name('') | err:FORG0001", "xs:Name('1a') | err:FORG0001",
      "xs:Name('a b') | err:FORG0001", "xs:Name(':a:b') | :a:b", "xs:NMTOKEN('') | err:FORG0001",
      "xs:NMTOKEN('a b') | err:FORG0001", "xs:NMTOKEN('1a:b.c') | 1a:b.c", "xs:language('') | err:FORG0001",
      "xs:language('xx-toolongsubtag') | err:FORG0001", "xs:language('de_AT') | err:FORG0001",
      "xs:language('de-AT') | de-AT", "string-length(xs:token('  a   b ')) | 3", "xs:token('') | ''",
      "string-length(xs:normalizedString('  a   b ')) | 8",
      "string-to-codepoints(xs:normalizedString(codepoints-to-string((97, 9, 98)))) | 97 32 98" })
  public void stringTypes(String query, String expected) {
    assertEquals(expected, run(query), query);
  }
}
