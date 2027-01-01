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
import java.util.Random;

import org.junit.jupiter.api.Test;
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

  /** XQuery 3.1 §3.9.1.3: adjacent text nodes are one, and one without a character is none. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '"', value = { "'' | \"\"", "'', '' | [ ]", "'x', '', 'y' | [x  y]",
      "text {''} | \"\"", "text {''}, <b/>, text {''} | <b/>", "'', <b/>, '' | <b/>", "'x', text {''}, 'y' | [xy]",
      "'', text {''}, '', 'y' | [ y]", "text {'x'}, '', 'y' | [x y]", "text {'x'}, '' | [x]", "document {''} | \"\"",
      "xs:untypedAtomic('') | \"\"", "<x y=''/>/@y/string() | \"\"", "for $t in (text {''}, 'x') return $t | [x]",
      "if (1 eq 1) then text {''} else () | \"\"", "<c>{''}</c>/node() | \"\"", "'', attribute a {1}, <b/> | <b/>",
      "text {''}, attribute a {1}, 'x' | [x]" })
  public void textWithoutCharacters(String content, String expected) {
    for (String constructor : new String[] { "<e>{%s}</e>", "element e {%s}", "<e>{''}{%s}{text {''}}</e>",
        "document {<e>{%s}</e>}/e", "document {%s}", "<f>{document {%s}}</f>", "<f>{<e>{%s}</e>}</f>/e" }) {
      if (constructor.contains("document {%s}") && content.contains("attribute")) {
        continue;
      }
      String nodes = "for $n in (" + constructor.formatted(content) + ")/node() return "
          + "if ($n instance of text()) then '[' || $n || ']' else $n";
      assertEquals(expected, run(nodes).replace("> <", "><").replace("] <", "]<").replace("> [", ">["), constructor);
    }
  }

  @Test
  public void contentWithoutCharactersIsNoContent() {
    assertEquals("true", run("deep-equal(<a>{''}</a>, <a/>)"));
    assertEquals("<a/>", run("<a>{'', text {''}}</a>").replace("></a>", "/>"));
    // the text that is copied stays as it is
    assertEquals("x|<a>x  y</a>",
                 run("let $t := text {'x'} return ($t || '|', <a>{$t, '', '', 'y'}</a>)").replace("| ", "|"));
  }

  /** Random content against the rules of the specification, applied one after the other. */
  @Test
  public void randomContent() {
    Random random = new Random(4);
    String[] atoms = { "''", "'x'", "'yz'", "text {''}", "text {'t'}", "<b/>", "document {''}",
        "document {'d', <b/>}" };
    String[] texts = { "", "x", "yz", "", "t", "<b/>", "", "d<b/>" };
    for (int i = 0; i < 500; i++) {
      StringBuilder content = new StringBuilder();
      StringBuilder expected = new StringBuilder();
      boolean afterAtomic = false;
      for (int k = random.nextInt(6); k >= 0; k--) {
        int atom = random.nextInt(atoms.length);
        content.append(atoms[atom]).append(k > 0 ? ", " : "");
        expected.append(afterAtomic && atom < 3 ? " " : "").append(texts[atom]);
        afterAtomic = atom < 3;
      }
      String nodes = expected.toString().replaceAll("[^<>/b]+", "[$0]");
      assertEquals(nodes,
                   run("string-join(for $n in <e>{" + content + "}</e>/node() return "
                       + "if ($n instance of text()) then '[' || $n || ']' else '<b/>', '')"),
                   content.toString());
    }
  }

  /** XQuery 3.1 §3.9.1.3 and the JSONiq extension to XQuery: only nodes and atomic items are content. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "<e>{[1]}</e> | jerr:JNTY0011", "<e>{1, {'a': 1}}</e> | jerr:JNTY0011",
      "<e>{1, 2, []}</e> | jerr:JNTY0011", "element e {[1], <b/>} | jerr:JNTY0011", "document {{}} | jerr:JNTY0011",
      "<e>{function() {1}}</e> | err:XQTY0105", "document {1, function() {1}} | err:XQTY0105",
      "copy $c := <a/> modify insert node [1] into $c return $c | jerr:JNTY0011",
      "copy $c := <a/> modify insert node (1, {}) into $c return $c | jerr:JNTY0011",
      "copy $c := <a><b/></a> modify replace node $c/b with {} return $c | jerr:JNTY0011",
      "<e>{null}</e> | <e>null</e>" })
  public void otherItemsAreNoContent(String query, String expected) {
    String result;
    try {
      result = run(query);
    } catch (QueryException e) {
      result = e.getCode().toString();
    }
    assertEquals(expected, result, query);
  }

  /** A new element has the namespaces of its name and of its parent. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "<a xmlns:p='v'>{element {QName('u','p:x')} {}}</a> | <a xmlns:p=\"v\"><p:x xmlns:p=\"u\"/></a>",
      "element {QName('u','e')} {element c {<d/>}} | <e xmlns=\"u\"><c xmlns=\"\"><d/></c></e>",
      "<e xmlns='u'>{element {QName('','c')} {}}</e> | <e xmlns=\"u\"><c xmlns=\"\"/></e>",
      "<e xmlns='u'><c xmlns=''/></e> | <e xmlns=\"u\"><c xmlns=\"\"/></e>", "element {'e'} {<c/>} | <e><c/></e>",
      "<e><c/></e> | <e><c/></e>",
      "declare default element namespace 'u'; element e {element {QName('','f')} {}} | <e xmlns=\"u\"><f xmlns=\"\"/></e>",
      "declare namespace p = 'u'; namespace-uri(element {QName('v','p:a')} {element {QName('u','p:x')} {}}/p:x) | u",
      "count(element {QName('v','p:a')} {element {QName('u','p:x')} {}}/*[?namespace-uri($$) eq 'u']) | 1" })
  public void namespacesOfNewElements(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** The prefix of a name stands for its namespace, also if it stands for another one in the parent. */
  @Test
  public void aPrefixIsBoundAgain() {
    String element = run("element {QName('v','p:a')} {element {QName('u','p:x')} {}}");
    assertEquals("<p:a xmlns:p=\"v\">", element.substring(0, element.indexOf('>') + 1));
    String child = element.substring(element.indexOf("<p:x "));
    assertEquals(true, child.contains(" xmlns:p=\"u\""), element);
  }
}
