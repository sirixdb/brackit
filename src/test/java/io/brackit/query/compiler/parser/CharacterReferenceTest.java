package io.brackit.query.compiler.parser;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.function.json.JSONParser;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.XMLChar;
import io.brackit.query.util.path.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * XQuery 3.1 A.2.3 normalizes the line endings that are written in a query, before it is parsed. §3.1.1 and §3.9.1
 * replace a character reference by its character, which is no line ending of the query.
 */
public class CharacterReferenceTest {
  private static String value(String query) {
    return ((Item) new Query(query).evaluate(new BrackitQueryContext())).atomize().stringValue();
  }

  /** The places where a reference can stand, with % in place of the text. */
  private static final String[] PLACES = { "'%'", "\"%\"", "concat(\"%\", \"\")", "string(<a>{\"%\"}</a>)",
      "string(<a>%</a>)", "string(<a b='%'/>/@b)", "string(<a b=\"%\"/>/@b)", "string(<a>{'%'}</a>)",
      "string(<a b=\"{'%'}\"/>/@b)", "string(text {'%'})", "string(attribute b {'%'})", "string(comment {'%'})",
      "string(element a {'%'})", "concat('%', '')" };

  @ParameterizedTest
  @CsvSource({ "a&#13;b, 13", "a&#xD;b, 13", "a&#xd;b, 13", "a&#00013;b, 13", "a&#10;b, 10", "a&#9;b, 9",
      "a&#x85;b, 133", "a&#x2028;b, 8232" })
  public void referencesKeepTheirCharacter(String text, int character) {
    for (String place : PLACES) {
      assertEquals("a" + (char) character + "b", value(place.replace("%", text)), place);
    }
  }

  @Test
  public void adjacentReferencesAreNotALineEnding() {
    for (String place : PLACES) {
      assertEquals("\r\n\r", value(place.replace("%", "&#13;&#10;&#13;")), place);
    }
  }

  @Test
  public void aReferenceMayBeAKey() {
    assertEquals("1", value("{'a&#13;b': 1}.'a&#13;b'"));
    assertEquals("1", value("{\"a&#13;b\": 1}.\"a&#xD;b\""));
    assertEquals("1", value("{\"a&#13;b\": 1}.'a&#xD;b'"));
    assertEquals("1", value("{'a&#13;b': 1}{\"a&#xD;b\"}.\"a&#13;b\""));
    assertEquals("1", value("{'a&#13;b': 1}.(codepoints-to-string((97, 13, 98)))"));
  }

  /** XQuery 3.1 §2.4.1 and §3.1.1: both kinds of string literal know the same references. */
  @Test
  public void predefinedEntitiesInBothKindsOfLiterals() {
    for (String place : PLACES) {
      assertEquals("<>&'\"", value(place.replace("%", "&lt;&gt;&amp;&apos;&quot;")), place);
      assertEquals("&lt;", value(place.replace("%", "&amp;lt;")), place);
    }
    assertEquals("a\"b\"", value("\"a&quot;b\"\"\""));
    assertEquals("[\"a\\\"\\n\"]", print("[\"a&quot;&#10;\"]"));
  }

  /**
   * A double-quoted literal is also a string of JSON, in which an ampersand is a character like any other. It stays
   * one where it cannot be the start of a reference.
   */
  @ParameterizedTest
  @ValueSource(strings = { "&", "a & b", "a&", "&&", "a&b", "a&b c;", "?a=1&b=2;", "& amp;", "&1;", "&;", "&-a;" })
  public void anAmpersandThatStartsNoReferenceIsTextInDoubleQuotes(String text) {
    assertEquals(text, value("\"" + text + "\""));
    assertEquals(text, value("\"" + text + "&amp;\"").replaceAll("&$", ""));
  }

  /** JSON has no references: what the JSON functions read stays as it is, and so do the names in a path. */
  @Test
  public void dataOutsideOfAQueryHasNoReferencesInDoubleQuotes() {
    assertEquals("a&#13;&amp;&b", ((Str) new JSONParser("\"a&#13;&amp;&b\"").parse()).stringValue());
    assertEquals(Path.parse("\"a&amp;b\""), new Path<QNm>().self().child(new QNm("a&amp;b")));
  }

  private static String print(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query(query).serialize(new BrackitQueryContext(), writer);
    writer.flush();
    return out.toString();
  }

  /** CR and CR LF as written in the query are one line ending. U+0085 and U+2028 are none in XML 1.0. */
  @Test
  public void writtenLineEndingsAreNormalized() {
    for (String place : PLACES) {
      String lf = place.contains("b='%'") || place.contains("b=\"%\"") ? " " : "\n";
      assertEquals("a" + lf + "b", value(place.replace("%", "a\rb")), place);
      assertEquals("a" + lf + "b", value(place.replace("%", "a\r\nb")), place);
      assertEquals("a" + lf + lf + "b", value(place.replace("%", "a\r\rb")), place);
      assertEquals("a" + lf + lf + "b", value(place.replace("%", "a\n\rb")), place);
      assertEquals("a\u0085\u2028b", value(place.replace("%", "a\u0085\u2028b")), place);
    }
    assertEquals("a\nb", value("string(<a><![CDATA[a\r\nb]]></a>)"));
    assertEquals("a\nb", value("string(<!--a\rb-->)"));
    assertEquals("a\nb", value("string(<?p a\rb?>)"));
    assertEquals("3", value("1\r+\r\n2"));
  }

  /**
   * XQuery 3.1 §3.9.1.1 and XML 1.0 §3.3.3: each tab, line feed and carriage return of an attribute value is a space.
   * References, enclosed expressions and computed attributes keep their characters.
   */
  @Test
  public void writtenWhitespaceInAnAttributeIsASpace() {
    for (String written : new String[] { "\t", "\n", "\r", "\r\n" }) {
      String kept = written.startsWith("\r") ? "\n" : written;
      assertAttribute(" a  b ", "\"%a%%b%\"", written);
      assertAttribute(" a  b ", "'%a%%b%'", written);
      assertAttribute("\t \n\r", "\"&#9;%&#10;&#xD;\"", written);
      assertAttribute(" \" \"", "\"%\"\"%\"\"\"", written);
      assertAttribute(" ' '", "'%''%'''", written);
      assertAttribute(" { } ", "\"%{{%}}%\"", written);
      assertAttribute(" < ", "\"%&lt;%\"", written);
      assertAttribute(" a" + kept + "b ", "\"%{'a%b'}%\"", written);
      assertAttribute(" a" + kept + "b ", "\"%{%<c>a%b</c>%}%\"", written);
      assertEquals("a" + kept + "b", value("string(attribute b {'a%b'})".replace("%", written)));
    }
    assertEquals("<a b=\"x y&#x9;z\"/>", print("<a b=\"x\ty&#9;z\"/>"));
  }

  private static void assertAttribute(String expected, String literal, String written) {
    assertEquals(expected, value("string(<a b=" + literal.replace("%", written) + "/>/@b)"), literal);
  }

  /** XQST0090: the reference names a character that XML does not have. */
  @ParameterizedTest
  @ValueSource(strings = { "&#0;", "&#1;", "&#x1F;", "&#xD800;", "&#xFFFE;", "&#x110000;", "&#99999999999999999999;" })
  public void referencesToNoCharacterAreRefused(String reference) {
    assertRefused("XQST0090", reference);
    QueryException e = assertThrows(QueryException.class, () -> new Query("\"" + reference + "\""), reference);
    assertEquals("XQST0090", e.getCode().getLocalName(), reference);
  }

  /** XPST0003: what starts like a reference has to be one. */
  @ParameterizedTest
  @ValueSource(strings = { "&#", "&#;", "&#x", "&#x;", "&#9", "&#xA", "&#a;", "&#xg;", "&#1a;", "&#\u0661;", "&foo;",
      "&f", "&" })
  public void incompleteReferencesAreRefused(String reference) {
    assertRefused("XPST0003", reference);
  }

  @ParameterizedTest
  @ValueSource(strings = { "\"", "\"abc", "\"abc&", "\"abc&a", "\"abc&a;", "\"&#", "\"a\\", "'", "'abc", "'abc&" })
  public void literalsWithoutAnEndAreRefused(String query) {
    QueryException e = assertThrows(QueryException.class, () -> new Query(query), query);
    assertEquals("XPST0003", e.getCode().getLocalName(), query);
    if (!query.contains("&#") && !query.contains(";")) {
      assertTrue(e.getMessage().contains("Unclosed string literal"), e.getMessage());
    }
  }

  @Test
  public void aBackslashInSingleQuotesIsACharacter() {
    assertEquals("a\\b\\", value("'a\\b\\'"));
  }

  @ParameterizedTest
  @ValueSource(strings = { "&#", "&#;", "&#x", "&#x;", "&#9", "&#a;", "&#xg;", "a&#1a;b", "&foo;", "&nbsp;", "&LT;",
      "&lt;&é;" })
  public void incompleteReferencesInDoubleQuotesAreRefused(String reference) {
    QueryException e = assertThrows(QueryException.class, () -> new Query("\"" + reference + "\""), reference);
    assertEquals("XPST0003", e.getCode().getLocalName(), reference);
    assertInstanceOf(Tokenizer.TokenizerException.class, e.getCause(), reference);
  }

  private static void assertRefused(String code, String reference) {
    for (String query : new String[] { "'" + reference + "'", "string('" + reference + "')", "<a>" + reference + "</a>",
        "<a b='" + reference + "'/>", "'" + reference }) {
      QueryException e = assertThrows(QueryException.class, () -> new Query(query), query);
      assertEquals(code, e.getCode().getLocalName(), query);
      assertInstanceOf(Tokenizer.TokenizerException.class, e.getCause(), query);
      assertFalse(e.getMessage().contains("Format specifier"), e.getMessage());
    }
  }

  /** Every character of the basic plane that XML has, by reference, in each notation and place. */
  @Test
  public void everyCharacterOfTheBasicPlane() {
    StringBuilder expected = new StringBuilder();
    StringBuilder references = new StringBuilder();
    for (int c = 0; c < 0x10000; c++) {
      if (XMLChar.isChar(c)) {
        expected.append((char) c);
        references.append(c % 2 == 0 ? "&#" + c + ";" : "&#x" + Integer.toHexString(c) + ";");
      }
    }
    for (String place : new String[] { "'%'", "\"%\"", "string(<a>%</a>)", "string(<a b='%'/>/@b)" }) {
      assertEquals(expected.toString(), value(place.replace("%", references)), place);
    }
  }
}
