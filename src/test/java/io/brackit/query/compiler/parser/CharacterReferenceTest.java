package io.brackit.query.compiler.parser;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.XMLChar;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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
  private static final String[] PLACES = { "'%'", "string(<a>%</a>)", "string(<a b='%'/>/@b)",
      "string(<a b=\"%\"/>/@b)", "string(<a>{'%'}</a>)", "string(<a b=\"{'%'}\"/>/@b)", "string(text {'%'})",
      "string(attribute b {'%'})", "string(comment {'%'})", "string(element a {'%'})", "concat('%', '')" };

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
    assertEquals("1", value("{'a&#13;b': 1}.(codepoints-to-string((97, 13, 98)))"));
  }

  /** CR and CR LF as written in the query are one line ending. U+0085 and U+2028 are none in XML 1.0. */
  @Test
  public void writtenLineEndingsAreNormalized() {
    for (String place : PLACES) {
      assertEquals("a\nb", value(place.replace("%", "a\rb")), place);
      assertEquals("a\nb", value(place.replace("%", "a\r\nb")), place);
      assertEquals("a\n\nb", value(place.replace("%", "a\r\rb")), place);
      assertEquals("a\n\nb", value(place.replace("%", "a\n\rb")), place);
      assertEquals("a\u0085\u2028b", value(place.replace("%", "a\u0085\u2028b")), place);
    }
    assertEquals("a\nb", value("string(<a><![CDATA[a\r\nb]]></a>)"));
    assertEquals("a\nb", value("string(<!--a\rb-->)"));
    assertEquals("a\nb", value("string(<?p a\rb?>)"));
    assertEquals("3", value("1\r+\r\n2"));
  }

  /** XQST0090: the reference names a character that XML does not have. */
  @ParameterizedTest
  @ValueSource(strings = { "&#0;", "&#1;", "&#x1F;", "&#xD800;", "&#xFFFE;", "&#x110000;", "&#99999999999999999999;" })
  public void referencesToNoCharacterAreRefused(String reference) {
    assertRefused("XQST0090", reference);
  }

  /** XPST0003: what starts like a reference has to be one. */
  @ParameterizedTest
  @ValueSource(strings = { "&#", "&#;", "&#x", "&#x;", "&#9", "&#xA", "&#a;", "&#xg;", "&#1a;", "&#\u0661;", "&foo;",
      "&f", "&" })
  public void incompleteReferencesAreRefused(String reference) {
    assertRefused("XPST0003", reference);
  }

  private static void assertRefused(String code, String reference) {
    for (String query : new String[] { "'" + reference + "'", "<a>" + reference + "</a>", "<a b='" + reference + "'/>",
        "'" + reference }) {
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
    for (String place : new String[] { "'%'", "string(<a>%</a>)", "string(<a b='%'/>/@b)" }) {
      assertEquals(expected.toString(), value(place.replace("%", references)), place);
    }
  }
}
