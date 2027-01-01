package io.brackit.query.compiler.parser;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Random;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.jdm.DocumentException;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.XMLChar;
import io.brackit.query.node.d2linked.PID2Node;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * XML 1.0 [2] Char includes U+10000 to U+10FFFF, and [4] NameStartChar U+10000 to U+EFFFF. XQuery 3.1 §3.9.1 and
 * §3.9.2 use these productions for the text and names of direct constructors.
 */
public class SupplementaryCharacterTest {
  private static final String[] CONTENT = { "string(<a>%</a>)", "string(<a b='%'/>/@b)", "string(<a b=\"%\"/>/@b)",
      "string(<!--%-->)", "string(<?p %?>)", "string(<a><![CDATA[%]]></a>)", "string(<a><!--%--></a>/comment())",
      "string(<a><?p %?></a>/processing-instruction())", "'%'", "\"%\"", "string(<a>{'%'}</a>)", "string(text {'%'})" };

  private static String value(String query) {
    return ((Item) new Query(query).evaluate(new BrackitQueryContext())).atomize().stringValue();
  }

  private static String print(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    new Query(query).serialize(new BrackitQueryContext(), writer);
    writer.flush();
    return out.toString();
  }

  private static String refusal(String query) {
    return assertThrows(QueryException.class, () -> new Query(query), query).getCode().getLocalName();
  }

  @ParameterizedTest
  @ValueSource(ints = { 0x10000, 0x1F600, 0x20000, 0xEFFFF, 0xF0000, 0x10FFFF, 0xE000, 0xFFFD })
  public void charactersAreContent(int character) {
    String text = Character.toString(character);
    for (String place : CONTENT) {
      for (String content : new String[] { text, "a" + text, text + "b", "a" + text + text + "b" }) {
        assertEquals(content, value(place.replace("%", content)), place);
      }
    }
    assertEquals(text, value("'&#" + character + ";'"));
    assertEquals(text, value("string(<a>&#x" + Integer.toHexString(character) + ";</a>)"));
  }

  @Test
  public void randomTextIsContent() {
    Random random = new Random(20270106);
    for (int run = 0; run < 200; run++) {
      StringBuilder text = new StringBuilder();
      for (int i = 0; i < 20; i++) {
        int c = random.nextInt(random.nextBoolean() ? 0x110000 : 0x3000);
        if (XMLChar.isChar(c) && c != '\r' && "{}<>&'\"-?]\\".indexOf(c) < 0) {
          text.appendCodePoint(c);
        }
      }
      String content = "x" + text + "x";
      for (String place : CONTENT) {
        assertEquals(content, value(place.replace("%", content)), place);
      }
    }
  }

  /** A surrogate that is not part of a pair is no character, nor are U+FFFE, U+FFFF and most controls. */
  @Test
  public void textWithoutCharactersIsRefused() {
    for (String text : new String[] { "\uD83D", "\uDE00", "\uDE00\uD83D", "a\uD83Db", "\uFFFE", "\uFFFF", "\u0001" }) {
      for (String constructor : new String[] { "<a>%</a>", "<a b='%'/>", "<!--%-->", "<?p %?>",
          "<a><![CDATA[%]]></a>" }) {
        assertEquals("XPST0003", refusal(constructor.replace("%", text)), constructor);
      }
    }
  }

  @Test
  public void charactersAreNames() {
    for (String name : new String[] { "\uD800\uDC00", "\uD842\uDFB7x", "x\uD842\uDFB7", "\uDB7F\uDFFF" }) {
      assertEquals("<" + name + "/>", print("<" + name + "></" + name + ">"));
      assertEquals("<a " + name + "=\"1\"/>", print("<a " + name + "='1'/>"));
      assertEquals("<" + name + "/>", print("<a><" + name + "/></a>/" + name));
      assertEquals("<?" + name + " v?>", print("<?" + name + " v?>"));
      assertEquals("<" + name + "/>", print("element {'" + name + "'} {}"));
      assertEquals("<?" + name + " v?>", print("processing-instruction {'" + name + "'} {'v'}"));
      assertEquals("1", print("let $" + name + " := 1 return $" + name));
      assertEquals("1", print("{\"" + name + "\": 1}." + name));
      assertEquals(name, value("string(QName('', '" + name + "'))"));
      assertEquals(name, new PID2Node(new QNm(name), new Str("v")).getName().stringValue());
    }
  }

  /** U+F0000 and above are characters, but not of names; U+0300 and the digits cannot start a name. */
  @Test
  public void otherCharactersAreNoNames() {
    for (String name : new String[] { "\uDB80\uDC00", "a\uDB80\uDC00", "\uDBFF\uDFFF", "\u0300a", "1a", "-a",
        "a\uD800" }) {
      assertEquals("XPST0003", refusal("<" + name + "/>"), name);
      assertSyntaxError("<?" + name + " v?>");
      assertEquals(false, XMLChar.isNCName(name), name);
      assertThrows(DocumentException.class, () -> new PID2Node(new QNm(name), new Str("v")), name);
    }
    for (String name : new String[] { "", ":", ".", "a:b", ".b", "a:" }) {
      assertEquals(false, XMLChar.isNCName(name), name);
    }
    assertEquals(true, XMLChar.isNCName("a\u0300-1"));
    assertEquals(true, XMLChar.isNCName("a.b"));
  }

  @Test
  public void charactersAreContentOfAPragma() {
    assertEquals("1", print("declare namespace p='p'; (# p:x \uD83D\uDE00 #) {1}"));
    assertEquals("XPST0003", refusal("declare namespace p='p'; (# p:x \uD83D #) {1}"));
    for (String end : new String[] { "", " ", "#", " #", " #)" }) {
      assertSyntaxError("declare namespace p='p'; (# p:x \uD83D\uDE00" + end);
    }
  }

  private static void assertSyntaxError(String query) {
    QueryException e = assertThrows(QueryException.class, () -> new Query(query), query);
    assertEquals("XPST0003", e.getCode().getLocalName(), query);
    assertInstanceOf(Tokenizer.TokenizerException.class, e.getCause(), query);
  }

  /** §3.9.1.1: a doubled quotation mark is one. */
  @Test
  public void escapedQuotationMarks() {
    assertEquals("\"x\"y\"\"z\"", value("string(<a b=\"\"\"x\"\"y\"\"\"\"z\"\"\"/>/@b)"));
    assertEquals("'x'y''z'", value("string(<a b='''x''y''''z'''/>/@b)"));
    assertEquals("x''y", value("string(<a b=\"x''y\"/>/@b)"));
    assertEquals("x\"\"y", value("string(<a b='x\"\"y'/>/@b)"));
  }

  /** A query that ends inside a constructor is a syntax error, and is reported as one. */
  @Test
  public void everyPrefixOfAConstructorIsRefused() {
    for (String query : new String[] { "<a b='x''y' c=\"z\">t</a>", "<!--a-b-->", "<?p a?b?>",
        "<a><![CDATA[x]]y]]></a>", "<\uD842\uDFB7>\uD83D\uDE00</\uD842\uDFB7>", "'x&#x41;&#65;&amp;'" }) {
      new Query(query);
      for (int length = 1; length < query.length(); length++) {
        assertSyntaxError(query.substring(0, length));
      }
    }
  }
}
