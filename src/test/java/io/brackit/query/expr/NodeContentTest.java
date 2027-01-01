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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/**
 * XQuery 3.1 §3.9.3.4 to §3.9.3.6: the content is atomized, each value is cast to a string, and the strings are joined
 * with one blank between each pair of them.
 */
public class NodeContentTest {
  private static String run(String query) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    return out.toString();
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '"', value = { "'x', '', 'y' | x..y", "'', '' | .", "'', 'x' | .x",
      "'x', '' | x.", "('', 1, '') | .1.", "'', '', 'x' | ..x", "'x', 'y' | x.y", "'x' | x",
      "1, 2.5, true() | 1.2.5.true", "<a/>, <b>x</b>, <c/> | .x.",
      "for $i in 1 to 3 return if ($i eq 2) then '' else $i | 1..3" })
  public void emptyStringsKeepTheirBlank(String content, String expected) {
    for (String constructor : new String[] { "text", "comment", "processing-instruction p", "attribute a" }) {
      String text = constructor.startsWith("p") ? expected.replaceFirst("^\\.+", "") : expected;
      assertEquals(text, run("translate(string(" + constructor + " {" + content + "}), ' ', '.')"), constructor);
      if (!constructor.startsWith("attribute")) {
        assertEquals(text,
                     run("translate(string(<e>{" + constructor + " {" + content + "}}</e>/node()), ' ', '.')"),
                     constructor);
      }
    }
  }

  /** Serialization 3.1 §5: a comment is printed as it is, so that it is the same one after it is read again. */
  @ParameterizedTest
  @ValueSource(strings = { "c", " c ", "", "a  b", "- " })
  public void commentsArePrintedAsTheyAre(String comment) {
    String text = "<e><!--" + comment + "--></e>";
    assertEquals(text, run("<e>{comment {'" + comment + "'}}</e>"));
    assertEquals(text, run(text));
    assertEquals("" + comment.length(), run("string-length(string(" + text + "/comment()))"));
  }

  /** Only the text constructor makes no node of an empty sequence. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '"', value = { "count(text {()}) | 0", "count(text {''}) | 1",
      "count(comment {()}) | 1", "count(processing-instruction p {()}) | 1", "count(attribute a {()}) | 1",
      "count(<e>{text {()}}</e>/node()) | 0", "count((1, text {()}, text {if (1 eq 2) then 1 else ()})) | 1",
      "count(<e>{comment {()}}</e>/node()) | 1", "string(comment {()}) | \"\"",
      "string(processing-instruction p {()}) | \"\"", "count(element e {text {()}, 'x', text {()}}/node()) | 1" })
  public void noContent(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  @ParameterizedTest
  @ValueSource(strings = { "comment {'a', '-'}", "comment {'', '-'}", "comment {'a--b'}", "comment {'a', 'b-'}" })
  public void hyphensOfComments(String query) {
    QueryException e = assertThrows(QueryException.class, () -> run(query));
    assertEquals("XQDY0072", e.getCode().getLocalName());
    // a blank after the last hyphen is enough
    assertEquals("2", run("string-length(comment {'-', ''})"));
  }
}
