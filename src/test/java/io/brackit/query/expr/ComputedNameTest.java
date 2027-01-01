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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.node.parser.DocumentParser;
import io.brackit.query.jdm.node.Node;
import io.brackit.query.atomic.QNm;
import io.brackit.query.QueryException;
import io.brackit.query.jdm.XMLChar;

/** XQuery 3.1 §3.9.3.1, §3.9.3.2: the names of computed elements and attributes, which rename uses, too. */
public class ComputedNameTest {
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
  @CsvSource(delimiter = '|', value = { "element {'p:x'} {} | <p:x xmlns:p=\"u1\"/>",
      "element {' p:x '} {} | <p:x xmlns:p=\"u1\"/>", "namespace-uri(element {'p:x'} {}) | u1",
      "local-name(element {'p:x'} {}) | x", "namespace-uri(attribute {'p:x'} {1}) | u1",
      "<e>{attribute {'p:x'} {1}}</e> | <e xmlns:p=\"u1\" p:x=\"1\"/>", "<e>{attribute {' x '} {1}}</e> | <e x=\"1\"/>",
      "<e>{attribute {'a.b-1'} {1}}</e> | <e a.b-1=\"1\"/>",
      "count(<e>{attribute {'p:x'} {1}, attribute {'x'} {1}}</e>/@p:x) | 1",
      "copy $d := <e a='1'/> modify rename node $d/@a as 'p:x' return $d | <e xmlns:p=\"u1\" xmlns=\"\" p:x=\"1\"/>",
      "copy $d := <e a='1'/> modify rename node $d as 'p:x' return namespace-uri($d) | u1" })
  public void aPrefixStandsForItsNamespace(String query, String expected) {
    assertEquals(expected, run("declare namespace p = 'u1'; " + query), query);
  }

  /** The default namespace is the one of elements, not of attributes. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "namespace-uri(element {'x'} {}) | u", "namespace-uri(element x {}) | u",
      "count(<e>{attribute {'x'} {1}}</e>/@x) | 1", "count(<e>{attribute x {1}}</e>/@x) | 1",
      "concat('-', namespace-uri(attribute {'x'} {1})) | -", "concat('-', namespace-uri(attribute x {1})) | -",
      "copy $d := <e a='1'/> modify rename node $d/@a as 'x' return count($d/@x) | 1",
      "copy $d := <e a='1'/> modify rename node $d as 'x' return namespace-uri($d) | u" })
  public void onlyElementsHaveTheDefaultNamespace(String query, String expected) {
    assertEquals(expected, run("declare default element namespace 'u'; " + query), query);
  }

  @ParameterizedTest
  @ValueSource(strings = { "", " ", "a b", ":a", "a:", "a:b:c", "1x", "-a", ".a", "q:x", "xmlns:p" })
  public void whatIsNoNameIsRefused(String name) {
    assertEquals("err:XQDY0074", run("element {'" + name + "'} {}"));
    assertEquals("err:XQDY0074", run("<e>{attribute {'" + name + "'} {1}}</e>"));
    assertEquals("err:XQDY0074", run("copy $d := <e a='1'/> modify rename node $d/@a as '" + name + "' return $d"));
    assertEquals("err:XQDY0074", run("copy $d := <e a='1'/> modify rename node $d as '" + name + "' return $d"));
  }

  @ParameterizedTest
  @ValueSource(strings = { "{'xmlns'}", "{QName('http://www.w3.org/2000/xmlns/', 'x')}",
      "{QName('http://www.w3.org/2000/xmlns/', 'p:x')}", "{QName('u', 'xmlns:x')}", "{QName('u', 'xml:x')}",
      "{QName('http://www.w3.org/XML/1998/namespace', 'x')}",
      "{QName('http://www.w3.org/XML/1998/namespace', 'p:x')}" })
  public void anAttributeIsNoNamespaceDeclaration(String name) {
    assertEquals("err:XQDY0044", run("<e>{attribute " + name + " {1}}</e>"));
    String newName = name.substring(1, name.length() - 1);
    assertEquals("err:XQDY0044", run("copy $d := <e a='1'/> modify rename node $d/@a as " + newName + " return $d"));
  }

  @Test
  public void namesOfAttributes() {
    assertEquals("err:XQDY0044", run("<e>{attribute xmlns {1}}</e>"));
    assertEquals("1", run("if (true()) then 1 else attribute xmlns {1}"));
    assertEquals("<e xml:lang=\"de\"/>", run("<e>{attribute {'xml:lang'} {'de'}}</e>"));
    assertEquals("<e xml:lang=\"de\"/>", run("<e>{attribute xml:lang {'de'}}</e>"));
    assertEquals("<xmlns/>", run("element {'xmlns'} {}"));
    assertEquals("err:XPTY0004", run("<e>{attribute {1} {1}}</e>"));
    assertEquals("err:XPTY0004", run("element {1} {}"));
  }

  /** §3.9.3.2: an attribute in a namespace gets a prefix, as its namespace was lost when the element was printed. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "<e>{attribute {QName('v','x')} {1}}</e> | <e xmlns:ns0=\"v\" ns0:x=\"1\"/>",
      "<e>{attribute {QName('v','x')} {1}, attribute {QName('w','x')} {2}, attribute x {3}}</e> | <e xmlns:ns0_1=\"w\" xmlns:ns0=\"v\" ns0:x=\"1\" ns0_1:x=\"2\" x=\"3\"/>",
      "<e>{attribute {QName('v','x')} {1}, attribute {QName('v','y')} {2}}</e> | <e xmlns:ns0=\"v\" ns0:x=\"1\" ns0:y=\"2\"/>",
      "<e xmlns='v'>{attribute {QName('v','x')} {1}}</e> | <e xmlns:ns0=\"v\" xmlns=\"v\" ns0:x=\"1\"/>",
      "copy $d := <e a='1'/> modify rename node $d/@a as QName('v','x') return $d | <e xmlns:ns0=\"v\" xmlns=\"\" ns0:x=\"1\"/>",
      "copy $d := <e a='1'/> modify insert node attribute {QName('v','a')} {2} into $d return $d | <e xmlns:ns0=\"v\" xmlns=\"\" a=\"1\" ns0:a=\"2\"/>",
      "namespace-uri(<e>{attribute {QName('v','x')} {1}}</e>/@*) | v" })
  public void aNamespaceOfAnAttributeHasAPrefix(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** XML Names: a full stop is a character of a name, but not its first one. */
  @Test
  public void namesWithFullStops() {
    assertTrue(XMLChar.isQName("a.b"));
    assertTrue(XMLChar.isQName("a."));
    assertFalse(XMLChar.isQName(".a"));
    assertFalse(XMLChar.isQName("a:b:c"));
    assertFalse(XMLChar.isQName(":a"));
    assertFalse(XMLChar.isQName("a:"));
    assertTrue(XMLChar.isNCName("a.b"));
    assertFalse(XMLChar.isNCName(".b"));
    assertTrue(XMLChar.isQName("a.b:c.d"));
    assertFalse(XMLChar.isQName("a:.d"));
    assertEquals("a.b", run("local-name-from-QName(QName('u', 'p:a.b'))"));
  }

  /** A node that is the name of an element is no part of its content. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "element {<a>b</a>} {0} | <b>0</b>", "element {text {'x'}} {0} | <x>0</x>",
      "element {element q {'r'}} {<c/>} | <r><c/></r>", "element {attribute q {'r'}} {} | <r/>",
      "element {comment {'r'}} {} | <r/>", "element {processing-instruction q {'r'}} {} | <r/>",
      "element {document {'r'}} {} | <r/>", "element {<a/>} {0} | err:XQDY0074",
      "element e {element {<a>b</a>} {0}} | <e><b>0</b></e>",
      "element e {element {element {<a>b</a>} {'c'}} {element {<a>d</a>} {}}} | <e><c><d/></c></e>",
      "name(attribute {element a {'b'}} {0}) | b" })
  public void aNodeIsTheName(String query, String expected) {
    assertEquals(expected, run(query), query);
  }

  /** Nothing but a name can follow there, so that the full stop is part of it and accesses no field. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "<a.b/> | <a.b/>", "<a.b>x</a.b > | <a.b>x</a.b>",
      "<a.b><c.d e.f='1'/></a.b> | <a.b><c.d e.f=\"1\"/></a.b>", "<e a.b='1' c='2'/> | <e a.b=\"1\" c=\"2\"/>",
      "<p.q:a.b xmlns:p.q='u'/> | <p.q:a.b xmlns:p.q=\"u\"/>", "<a./> | <a./>", "<a..b/> | <a..b/>",
      "<?a.b v?> | <?a.b v?>", "processing-instruction {' a.b '} {'v'} | <?a.b v?>",
      "count(<e><?a.b v?><?a v?></e>/processing-instruction('a.b')) | 1",
      "<e>{let $o := {'x': {'y': 5}} return <f.g h.i='{$o.x.y}'>{$o.x.y}</f.g>}</e> | <e><f.g h.i=\"5\">5</f.g></e>",
      "processing-instruction {'.b'} {'v'} | err:XQDY0041", "processing-instruction {'a:b'} {'v'} | err:XQDY0041",
      "<.a/> | err:XPST0003", "<a .b='1'/> | err:XPST0003", "<a.b></a.c> | err:XPST0003", "<a.b></a> | err:XPST0003",
      "<a></a.b> | err:XPST0003", "let $a := {'b': 1} return $a.b | 1", "<e><a>1</a></e>/a.b | err:XPST0003",
      "let $o := {'x': <e><y>1</y></e>} return $o.x/y/text() | 1" })
  public void fullStopsInMarkupAndStrings(String query, String expected) {
    assertEquals(expected, run(query));
  }

  /** An element keeps its namespace when its parent has another default namespace, in the output and in memory. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "%s {<c/>} | <e xmlns=\"u\"><c xmlns=\"\"/></e>",
      "%s {element c {<d/>}} | <e xmlns=\"u\"><c xmlns=\"\"><d/></c></e>",
      "%s {element {QName('u', 'c')} {<d/>}} | <e xmlns=\"u\"><c><d xmlns=\"\"/></c></e>",
      "%s {element {QName('u', 'c')} {element d {}}} | <e xmlns=\"u\"><c><d xmlns=\"\"/></c></e>",
      "%s {<p:c><d/></p:c>} | <e xmlns=\"u\"><p:c xmlns:p=\"z\"><d xmlns=\"\"/></p:c></e>",
      "%s {let $c := <p:c><d/></p:c> return $c} | <e xmlns=\"u\"><p:c xmlns:p=\"z\"><d xmlns=\"\"/></p:c></e>",
      "%s {let $c := <c xmlns='w'><d/></c> return $c/*} | <e xmlns=\"u\"><d xmlns=\"w\"/></e>",
      "%s {document {<c/>}} | <e xmlns=\"u\"><c xmlns=\"\"/></e>",
      "%s {if (1 eq 1) then <c/> else ()} | <e xmlns=\"u\"><c xmlns=\"\"/></e>",
      "<e xmlns='v'>{element {QName('', 'c')} {}}</e> | <e xmlns=\"v\"><c xmlns=\"\"/></e>",
      "<e xmlns='v'><p:c>{element {QName('', 'c')} {}}</p:c></e> | <e xmlns=\"v\"><p:c xmlns:p=\"z\"><c xmlns=\"\"/></p:c></e>",
      "element e {element {QName('u', 'f')} {element g {}}} | <e><f xmlns=\"u\"><g xmlns=\"\"/></f></e>",
      "element {QName('u', 'p:e')} {<c/>} | <p:e xmlns:p=\"u\"><c/></p:e>",
      "element e {element c {<d/>}} | <e><c><d/></c></e>", "%s {attribute c {1}} | <e xmlns=\"u\" c=\"1\"/>" })
  public void noOtherNamespaceThroughTheParent(String constructor, String expected) {
    String query = "declare namespace p = 'z'; " + constructor.formatted("element {QName('u', 'e')}");
    assertEquals(expected, run(query));
  }

  /** What is read back from the output has the same names as the constructed tree, whatever the namespaces are. */
  @Test
  public void randomNamespaces() {
    Random random = new Random(5);
    String names =
        "string-join(for $n in $e/descendant-or-self::* return concat('{', namespace-uri($n), '}', local-name($n)), ' ')";
    for (int i = 0; i < 400; i++) {
      StringBuilder expected = new StringBuilder();
      String tree = tree(random, 3, expected);
      String constructed = run("let $e := " + tree + " return " + names);
      assertEquals(expected.toString().trim(), constructed, tree);
      // the output is a direct constructor of the same tree
      assertEquals(constructed, run("let $e := " + run(tree) + " return " + names), tree);
      assertEquals(constructed.replace(" ", "|"),
                   run("let $e := " + tree
                       + " return string-join(for $n in $e/descendant-or-self::* return concat('{', "
                       + "if (contains(name($n), ':')) then namespace-uri($n) "
                       + "else namespace-uri-from-QName(resolve-QName('x', $n)), '}', local-name($n)), '|')"),
                   tree);
    }
  }

  /**
   * The default namespace of a parsed document is declared once at its root, and has to come along with a part of it.
   */
  @Test
  public void partsOfADocument() {
    BrackitQueryContext ctx = new BrackitQueryContext();
    Node<?> document = ctx.getNodeFactory()
                          .build(new DocumentParser("<c xmlns='w' xmlns:p='z'><d><f xmlns=''/></d><p:g><h/></p:g></c>"));
    ctx.bind(new QNm("doc"), document);
    for (String[] parts : new String[][] { { "d", "<e><d xmlns=\"w\"><f xmlns=\"\"/></d></e>" }, { "p:g",
        "<e><p:g xmlns:p=\"z\"><h xmlns=\"w\"/></p:g></e>" } }) {
      StringWriter out = new StringWriter();
      new Query("declare namespace p = 'z'; declare namespace w = 'w'; declare variable $doc external; <e>{$doc/w:c/"
          + (parts[0].equals("d") ? "w:d" : parts[0]) + "}</e>").serialize(ctx, new PrintWriter(out, true));
      assertEquals(parts[1], out.toString());
    }
  }

  private static String tree(Random random, int depth, StringBuilder names) {
    String uri = List.of("", "u", "v").get(random.nextInt(3));
    String prefix = uri.isEmpty() || random.nextBoolean() ? "" : uri + "x:";
    String name = "n" + random.nextInt(9);
    names.append('{').append(uri).append('}').append(name).append(' ');
    StringBuilder content = new StringBuilder();
    for (int i = depth == 0 ? 0 : random.nextInt(3); i > 0; i--) {
      String child = tree(random, depth - 1, names);
      content.append(content.isEmpty() ? "" : ", ").append(switch (random.nextInt(4)) {
        case 0 -> "let $c" + depth + " := " + child + " return $c" + depth;
        case 1 -> "document {" + child + "}";
        case 2 -> "(" + child + ", ())";
        default -> child;
      });
    }
    return switch (random.nextInt(2)) {
      case 0 -> "<" + prefix + name + (prefix.isEmpty() ? " xmlns='" + uri + "'" : " xmlns:" + uri + "x='" + uri + "'")
          + (content.isEmpty() ? "/>" : ">{" + content + "}</" + prefix + name + ">");
      default -> "element {QName('" + uri + "', '" + prefix + name + "')} {" + content + "}";
    };
  }
}
