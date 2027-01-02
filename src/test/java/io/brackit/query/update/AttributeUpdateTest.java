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
package io.brackit.query.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Una;
import io.brackit.query.jdm.node.Node;
import io.brackit.query.node.parser.DocumentParser;

/** XQuery Update 1.0 §3.2.2: the names of an element and its attributes are checked after all updates of a query. */
public class AttributeUpdateTest {
  private static String print(Object item) {
    StringWriter out = new StringWriter();
    QueryContext ctx = new BrackitQueryContext();
    ctx.setContextItem((Node<?>) item);
    new Query("$$/*").serialize(ctx, new PrintWriter(out, true));
    return out.toString();
  }

  /** The document after the updates, or the code of the error, after which the document is as before. */
  private static String updated(String document, String updates) {
    QueryContext ctx = new BrackitQueryContext();
    Node<?> node = ctx.getNodeFactory().build(new DocumentParser(document));
    String before = print(node);
    ctx.setContextItem(node);
    try {
      new Query(updates).execute(ctx);
    } catch (QueryException e) {
      assertEquals(before, print(node), updates);
      return e.getCode().getLocalName();
    }
    return print(node);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '~', value = {
      "delete node $$/e/@a, insert node attribute a {3} into $$/e | <e b=\"2\" a=\"3\"/>",
      "insert node attribute a {3} into $$/e, delete node $$/e/@a | <e b=\"2\" a=\"3\"/>",
      "rename node $$/e/@a as 'b', rename node $$/e/@b as 'a' | <e b=\"1\" a=\"2\"/>",
      "rename node $$/e/@a as 'b', rename node $$/e/@b as 'c' | <e b=\"1\" c=\"2\"/>",
      "rename node $$/e/@a as 'b', delete node $$/e/@b | <e b=\"1\"/>",
      "rename node $$/e/@b as 'a', delete node $$/e/@a | <e a=\"2\"/>",
      "rename node $$/e/@a as 'c', delete node $$/e/@a | <e b=\"2\"/>",
      "rename node $$/e/@a as 'c', insert node attribute a {3} into $$/e | <e c=\"1\" b=\"2\" a=\"3\"/>",
      "insert node attribute b {3} into $$/e, replace node $$/e/@b with () | <e a=\"1\" b=\"3\"/>",
      "replace node $$/e/@a with attribute b {3}, delete node $$/e/@b | <e b=\"3\"/>",
      "replace node $$/e/@a with attribute b {3}, replace node $$/e/@b with attribute a {4} | <e b=\"3\" a=\"4\"/>",
      "replace node $$/e/@a with attribute b {3}, rename node $$/e/@b as 'a' | <e a=\"2\" b=\"3\"/>",
      "replace node $$/e/@a with (attribute a {3}, attribute c {4}) | <e b=\"2\" a=\"3\" c=\"4\"/>",
      "replace node $$/e/@a with attribute c {3}, delete node $$/e/@a | <e b=\"2\" c=\"3\"/>",
      "replace node $$/e/@a with attribute c {3}, rename node $$/e/@a as 'b' | <e b=\"2\" c=\"3\"/>",
      "replace node $$/e/@a with attribute c {3}, replace value of node $$/e/@a with 4 | <e b=\"2\" c=\"3\"/>",
      "replace value of node $$/e/@a with 4, rename node $$/e/@a as 'c' | <e c=\"4\" b=\"2\"/>",
      "replace value of node $$/e/@a with 4, delete node $$/e/@b | <e a=\"4\"/>",
      "delete node $$/e/@a, delete node $$/e/@a | <e b=\"2\"/>", "rename node $$/e/@a as 'a' | <e a=\"1\" b=\"2\"/>",
      "insert node attribute a {3} into $$/e | XUDY0021", "rename node $$/e/@a as 'b' | XUDY0021",
      "rename node $$/e/@a as 'c', rename node $$/e/@b as 'c' | XUDY0021",
      "replace node $$/e/@a with attribute b {3} | XUDY0021",
      "replace node $$/e/@a with (attribute c {3}, attribute c {4}) | XUDY0021",
      "insert node attribute c {3} into $$/e, insert node attribute c {4} into $$/e | XUDY0021",
      "insert node (attribute c {3}, attribute c {4}) into $$/e | XUDY0021",
      "delete node $$/e/@b, rename node $$/e/@a as 'c', insert node attribute c {3} into $$/e | XUDY0021",
      "rename node $$/e/@a as 'x', rename node $$/e/@a as 'y' | XUDY0015",
      "replace node $$/e/@a with (), replace node $$/e/@a with () | XUDY0016" })
  public void theLastStateCounts(String updates, String expected) {
    assertEquals(expected, updated("<e a='1' b='2'/>", updates), updates);
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '~', value = {
      "insert node attribute a {3} before $$/r/e | <r a=\"3\"><e a=\"1\"/></r>",
      "insert node attribute a {3} before $$/r/e, insert node attribute a {4} after $$/r/e | XUDY0021",
      "insert node attribute a {3} into $$/r, delete node $$/r/e/@a | <r a=\"3\"><e/></r>",
      "insert node (attribute a {3}, 'x') into $$/r, insert node attribute a {4} into $$/r/e | XUDY0021",
      "insert node <x/> into $$/r, rename node $$/r/e/@a as 'b' | <r><e b=\"1\"/><x xmlns=\"\"/></r>",
      "delete node $$/r/e, insert node attribute a {3} into $$/r/e | XUDY0021",
      "replace node $$/r/e with <f a='2'/>, rename node $$/r/e/@a as 'b' | <r><f xmlns=\"\" a=\"2\"/></r>" })
  public void eachElementHasItsOwnNames(String updates, String expected) {
    assertEquals(expected, updated("<r><e a='1'/></r>", updates), updates);
  }

  /** XUDY0023 and XUDY0024: a prefix has one namespace at an element. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '~', value = {
      "insert node attribute {QName('v', 'p:x')} {3} into $$/r/e | XUDY0023",
      "rename node $$/r/e/@a as QName('v', 'p:x') | XUDY0023", "rename node $$/r/e as QName('v', 'p:x') | XUDY0023",
      "replace node $$/r/e/@a with attribute {QName('v', 'p:x')} {3} | XUDY0023",
      "insert node attribute {QName('v', 'p:x')} {3} before $$/r/e | XUDY0023",
      "insert node (attribute {QName('v', 'q:x')} {3}, attribute {QName('w', 'q:y')} {3}) into $$/r/e | XUDY0024",
      "rename node $$/r/e as QName('v', 'q:x'), insert node attribute {QName('w', 'q:y')} {3} into $$/r/e | XUDY0024",
      "rename node $$/r/e as QName('v', 'q:x'), rename node $$/r/e/@a as QName('w', 'q:y') | XUDY0024",
      "delete node $$/r/e/@a, rename node $$/r/e/@a as QName('v', 'q:y'), rename node $$/r/e as QName('w', 'q:y') | XUDY0024",
      "insert node attribute {QName('u', 'p:x')} {3} into $$/r/e | <r xmlns:p=\"u\"><e a=\"1\" p:x=\"3\"/></r>",
      "insert node (attribute {QName('v', 'q:x')} {3}, attribute {QName('v', 'q:y')} {4}) into $$/r/e | <r xmlns:p=\"u\"><e xmlns:q=\"v\" a=\"1\" q:x=\"3\" q:y=\"4\"/></r>",
      "insert node (attribute {QName('v', 'q:x')} {3}, attribute {QName('v', 's:x')} {4}) into $$/r/e | XUDY0021",
      "insert node attribute {QName('v', 'q:a')} {3} into $$/r/e | <r xmlns:p=\"u\"><e xmlns:q=\"v\" a=\"1\" q:a=\"3\"/></r>",
      "rename node $$/r/e/@a as QName('v', 'q:a'), rename node $$/r/e as QName('v', 'q:e') | <r xmlns:p=\"u\"><q:e xmlns:q=\"v\" q:a=\"1\"/></r>",
      "rename node $$/r/e/@a as QName('http://www.w3.org/XML/1998/namespace', 'xml:a') | <r xmlns:p=\"u\"><e xml:a=\"1\"/></r>",
      "rename node $$/r as QName('v', 'q:r'), rename node $$/r/e as QName('w', 'q:e') | <q:r xmlns:q=\"v\" xmlns:p=\"u\"><q:e xmlns:q=\"w\" a=\"1\"/></q:r>",
      "insert node attribute {QName('v', 'q:x')} {3} into $$/r, rename node $$/r/e as QName('w', 'q:e') | <r xmlns:q=\"v\" xmlns:p=\"u\" q:x=\"3\"><q:e xmlns:q=\"w\" a=\"1\"/></r>",
      "rename node $$/r as QName('v', 'q:r'), insert node attribute {QName('w', 'q:x')} {3} into $$/r/e | <q:r xmlns:q=\"v\" xmlns:p=\"u\"><e xmlns:q=\"w\" a=\"1\" q:x=\"3\"/></q:r>",
      "rename node $$/r as QName('v', 'q:r'), rename node $$/r/e/@a as QName('w', 'q:x') | <q:r xmlns:q=\"v\" xmlns:p=\"u\"><e xmlns:q=\"w\" q:x=\"1\"/></q:r>" })
  public void aPrefixHasOneNamespace(String updates, String expected) {
    assertEquals(expected, updated("<r xmlns:p='u'><e a='1'/></r>", updates), updates);
  }

  /** The name without a prefix of an element binds the default namespace, for this element only. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '~', value = {
      "rename node $$/r as QName('v', 'r') | <r xmlns=\"v\"><e xmlns=\"\" a=\"1\"><f/></e><g xmlns=\"w\"/>t</r>",
      "rename node $$/r/e as QName('v', 'x') | <r><x xmlns=\"v\" a=\"1\"><f xmlns=\"\"/></x><g xmlns=\"w\"/>t</r>",
      "rename node $$/r as QName('v', 'r'), rename node $$/r/e as QName('x', 'e') | <r xmlns=\"v\"><e xmlns=\"x\" a=\"1\"><f xmlns=\"\"/></e><g xmlns=\"w\"/>t</r>",
      "rename node $$/r as QName('v', 'r'), rename node $$/r/e as QName('v', 'e') | <r xmlns=\"v\"><e xmlns=\"v\" a=\"1\"><f xmlns=\"\"/></e><g xmlns=\"w\"/>t</r>",
      "rename node $$/r as QName('v', 'q:r') | <q:r xmlns:q=\"v\"><e a=\"1\"><f/></e><g xmlns=\"w\"/>t</q:r>",
      "rename node $$/r as 's' | <s><e a=\"1\"><f/></e><g xmlns=\"w\"/>t</s>",
      "rename node $$/r/w:g as QName('w', 'h') | <r><e a=\"1\"><f/></e><h xmlns=\"w\"/>t</r>",
      "rename node $$/r/w:g as QName('v', 'h') | XUDY0023", "rename node $$/r/w:g as 'h' | XUDY0023" })
  public void theDefaultNamespaceOfARenamedElement(String updates, String expected) {
    assertEquals(expected,
                 updated("<r><e a='1'><f/></e><g xmlns='w'/>t</r>", "declare namespace w = 'w'; " + updates),
                 updates);
  }

  @Test
  public void anAttributeWithoutAParent() {
    StringWriter out = new StringWriter();
    new Query("copy $d := attribute a {1} modify rename node $d as QName('v', 'p:b') return <e>{$d}</e>").serialize(new BrackitQueryContext(),
                                                                                                                    new PrintWriter(out,
                                                                                                                                    true));
    assertEquals("<e xmlns:p=\"v\" p:b=\"1\"/>", out.toString());
  }

  /** A node deletes itself and not another one that has the same name for the moment. */
  @Test
  public void anAttributeDeletesItself() {
    for (String deleted : new String[] { "1", "2" }) {
      Node<?> element = new BrackitQueryContext().getNodeFactory().element(new QNm("e"));
      Node<?> first = element.setAttribute(new QNm("a"), new Una("1"));
      Node<?> second = element.setAttribute(new QNm("b"), new Una("2"));
      first.setName(new QNm("b"));
      (deleted.equals("1") ? first : second).delete();
      assertEquals(deleted.equals("1") ? "2" : "1", element.getAttribute(new QNm("b")).getValue().stringValue());
      assertTrue(element.deleteAttribute(new QNm("b")));
      assertTrue(!element.deleteAttribute(new QNm("b")));
      assertTrue(!element.hasAttributes());
    }
  }

  private record Name(String uri, String prefix, String local) {
    String expanded() {
      return "{" + uri + "}" + local;
    }

    String query() {
      return "QName('" + uri + "', '" + (prefix.isEmpty() ? "" : prefix + ":") + local + "')";
    }
  }

  private static final Name[] NAMES = { new Name("", "", "a"), new Name("", "", "b"), new Name("", "", "c"), new Name(
                                                                                                                      "",
                                                                                                                      "",
                                                                                                                      "d"),
      new Name("u", "p", "a"), new Name("u", "p", "b"), new Name("u", "q", "a"), new Name("v", "q", "a"), new Name("v",
                                                                                                                   "s",
                                                                                                                   "b"),
      new Name("v", "p", "c") };

  /** Random updates of one element in any order give the state that their meaning gives, or its error. */
  @Test
  public void randomUpdates() {
    Random random = new Random(20260731);
    int refused = 0;
    for (int run = 0; run < 3000; run++) {
      List<String> updates = new ArrayList<>();
      List<Name> newNames = new ArrayList<>();
      List<String> attributes = new ArrayList<>();
      int value = 10;
      for (String old : new String[] { "a", "b", "c" }) {
        String target = "node $$/e/@" + old;
        String name = "{}" + old;
        String content = old;
        boolean stays = true;
        if (random.nextInt(4) == 0) {
          updates.add("delete " + target);
          stays = false;
        }
        if (random.nextInt(3) == 0) {
          Name newName = NAMES[random.nextInt(NAMES.length)];
          newNames.add(newName);
          updates.add("rename " + target + " as " + newName.query());
          name = newName.expanded();
        }
        if (random.nextInt(4) == 0) {
          content = "" + value++;
          updates.add("replace value of " + target + " with " + content);
        }
        if (random.nextInt(4) == 0) {
          List<String> inserted = new ArrayList<>();
          for (int i = random.nextInt(3); i > 0; i--) {
            inserted.add(attribute(NAMES[random.nextInt(NAMES.length)], value++, newNames, attributes));
          }
          updates.add("replace " + target + " with (" + String.join(", ", inserted) + ")");
          stays = false;
        }
        if (stays) {
          attributes.add(name + "=" + content);
        }
      }
      for (int i = random.nextInt(3); i > 0; i--) {
        updates.add("insert node " + attribute(NAMES[random.nextInt(NAMES.length)], value++, newNames, attributes)
            + " into $$/e");
      }
      Collections.shuffle(updates, random);

      Set<String> errors = new TreeSet<>();
      for (Name name : newNames) {
        if (name.prefix().equals("p") && !name.uri().equals("u")) {
          errors.add("XUDY0023");
        }
        for (Name other : newNames) {
          if (!name.prefix().isEmpty() && name.prefix().equals(other.prefix()) && !name.uri().equals(other.uri())) {
            errors.add("XUDY0024");
          }
        }
      }
      if (attributes.stream().map(a -> a.substring(0, a.indexOf('='))).distinct().count() < attributes.size()) {
        errors.add("XUDY0021");
      }
      if (updates.isEmpty()) {
        continue;
      }
      String query = String.join(", ", updates);
      QueryContext ctx = new BrackitQueryContext();
      Node<?> node = ctx.getNodeFactory().build(new DocumentParser("<e xmlns:p='u' a='a' b='b' c='c'/>"));
      String before = print(node);
      ctx.setContextItem(node);
      try {
        new Query(query).execute(ctx);
        assertEquals(Set.of(), errors, query);
        Set<String> result = new TreeSet<>();
        try (var all = node.getFirstChild().getAttributes()) {
          for (Node<?> attribute = all.next(); attribute != null; attribute = all.next()) {
            QNm name = attribute.getName();
            result.add("{" + name.getNamespaceURI() + "}" + name.getLocalName() + "=" + attribute.getValue()
                                                                                                 .stringValue());
            if (!name.getPrefix().isEmpty()) {
              assertEquals(name.getNamespaceURI(), node.getFirstChild().getScope().resolvePrefix(name.getPrefix()));
            }
          }
        }
        assertEquals(new TreeSet<>(attributes), result, query);
      } catch (QueryException e) {
        refused++;
        assertTrue(errors.contains(e.getCode().getLocalName()), query + ": " + e.getMessage() + " " + errors);
        assertEquals(before, print(node), query);
      }
    }
    assertTrue(refused > 500 && refused < 2500, "" + refused);
  }

  private static String attribute(Name name, int value, List<Name> newNames, List<String> attributes) {
    newNames.add(name);
    attributes.add(name.expanded() + "=" + value);
    return "attribute {" + name.query() + "} {" + value + "}";
  }
}
