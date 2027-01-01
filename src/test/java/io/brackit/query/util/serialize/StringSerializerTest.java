package io.brackit.query.util.serialize;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.params.provider.CsvSource;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import io.brackit.query.util.io.IOUtils;
import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.Dbl;
import io.brackit.query.atomic.Dec;
import io.brackit.query.atomic.Flt;
import io.brackit.query.atomic.Numeric;
import io.brackit.query.atomic.Int32;
import io.brackit.query.function.json.JSONParser;
import io.brackit.query.jsonitem.array.DArray;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests of {@code org.brackit.xquery.util.StringSerializer}.
 */
public class StringSerializerTest {

  /**
   * Tests the {@code org.brackit.xquery.util.StringSerializer} without formatting.
   *
   * @throws IOException If there is trouble reading the test resource file
   */
  @Test
  public final void testStringSerializer() throws IOException {
    final PrintStream output = IOUtils.createBuffer();
    final String expected = getExpected("obj");

    try (StringSerializer serializer = new StringSerializer(output)) {
      serializer.setFormat(false);
      serializer.serialize(new JSONParser(expected).parse());
    }

    // Expected has formatting, strip that to check setFormat(false)
    assertEquals(expected.replaceAll("[\\s\\r\\n]", ""), output.toString());
  }

  /**
   * Tests the {@code org.brackit.xquery.util.StringSerializer} serializing a JSON object with double space
   * formatting turned on.
   *
   * @throws IOException If there is trouble reading from the test resource file
   */
  @Test
  public final void testSetFormatDoubleIndent() throws IOException {
    final PrintStream output = IOUtils.createBuffer();
    final String expected = getExpected("obj");

    try (StringSerializer serializer = new StringSerializer(output)) {
      serializer.setFormat(true);
      serializer.setIndent("  ");
      serializer.serialize(new JSONParser(expected).parse());
    }

    assertEquals(expected, output.toString());
  }

  /**
   * Tests the {@code org.brackit.xquery.util.StringSerializer} serializing a JSON array with single space
   * indentation formatting turned on.
   *
   * @throws IOException If there is trouble reading from the test resource file
   */
  @Test
  public final void testSetFormatSingleIndent() throws IOException {
    final PrintStream output = IOUtils.createBuffer();
    final String expected = getExpected("array");

    try (StringSerializer serializer = new StringSerializer(output)) {
      serializer.setFormat(true);
      serializer.setIndent(" ");
      serializer.serialize(new JSONParser(expected).parse());
    }

    assertEquals(expected, output.toString());
  }

  /**
   * Tests the {@code org.brackit.xquery.util.StringSerializer} serializing a typed sequence with double space
   * indentation formatting turned on. Sequences that don't implement {@code org.brackit.xquery.xdm.Item} are
   * handled slightly differently in the serializer.
   *
   * @throws IOException If there is trouble reading from the test resource file
   */
  @Test
  public final void testNonItemSeqSerialization() throws IOException {
    final PrintStream output = IOUtils.createBuffer();
    final String expected = getExpected("typed-seq");
    final String query = """
                   let $people :=
                       [
                           { "first_name" : "Caitlin", "last_name" : "Harris" },
                           { "first_name" : "Kylie", "last_name" : "Smith" }
                       ]
                   let $result :=
                       for $names in $people
                       return {
                           "first" : $names.first_name,
                           "last" : $names.last_name
                       }
                   return [$result]
        """;

    try (StringSerializer serializer = new StringSerializer(output)) {
      serializer.setFormat(true);
      serializer.setIndent("  ");
      serializer.serialize(new Query(query).execute(new BrackitQueryContext()));
    }

    assertEquals(expected, output.toString());
  }

  /**
   * Gets the expected JSON output from test resource file.
   *
   * @param format A test file's format
   * @return The expected JSON value
   * @throws IOException If there is trouble reading the JSON test resource
   */
  private final String getExpected(final String format) throws IOException {
    return Files.readString(Path.of("src/test/resources/json/formatted-" + format + ".json"), UTF_8);
  }

  /** Serialization 3.1 §9: a number that JSON does not have is an error, SERE0020, wherever it stands. */
  @ParameterizedTest
  @ValueSource(strings = { "[%]", "{\"a\":%}", "[1,[{\"a\":%}]]", "[(1,%)]", "{\"a\":(1,%)}", "(1,[%])" })
  public void aNumberThatJsonDoesNotHaveIsAnError(String query) {
    for (String number : new String[] { "xs:double('INF')", "xs:double('-INF')", "xs:double('NaN')", "xs:float('INF')",
        "xs:float('-INF')", "xs:float('NaN')" }) {
      for (boolean format : new boolean[] { false, true }) {
        QueryException e = assertThrows(QueryException.class, () -> print(query.replace("%", number), format), number);
        assertEquals("SERE0020", e.getCode().getLocalName(), number);
      }
      QueryException e = assertThrows(QueryException.class,
                                      () -> print("bit:serialize(" + query.replace("%", number) + ")", false),
                                      number);
      assertEquals("SERE0020", e.getCode().getLocalName(), number);
    }
  }

  /** Outside of arrays and objects the text of the number is written, as by the adaptive method. */
  @Test
  public void numbersOutsideOfJsonAreText() {
    assertEquals("INF -INF NaN<a>INF</a>",
                 print("xs:double('INF'), xs:float('-INF'), xs:double('NaN'), <a>{xs:double('INF')}</a>", false));
    assertEquals("[\"INF\",\"NaN\"]", print("['INF', xs:untypedAtomic('NaN')]", false));
  }

  @Test
  public void everyOtherNumberIsWritten() {
    assertEquals("[0,-1,9,1.5,-0,0.5,100000,1.0E20,1.0E-10,3.4028235E38,99999999999999999999]",
                 print("[0,-1,9,1.5,-0e0,0.5e0,1e5,1e20,1e-10,xs:float('3.4028235E38'),99999999999999999999]", false));
  }

  /** Serialization 3.1 §9 permits exponent notation. A stored decimal need not expand its exponent. */
  @Test
  public void storedDecimalWithHugeExponent() throws IOException, InterruptedException {
    Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                                         "-Xmx64m",
                                         "--enable-preview",
                                         "--add-modules=jdk.incubator.vector",
                                         "-cp",
                                         System.getProperty("surefire.test.class.path",
                                                            System.getProperty("java.class.path")),
                                         StringSerializerTest.class.getName()).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes(), UTF_8);
    assertEquals(0, process.waitFor(), output);
  }

  public static void main(String[] args) {
    // A storage adapter can provide a compact representation independently of the XPath string value.
    Dec stored = new Dec(new BigDecimal("1E+1000000000")) {
      @Override
      public String toString() {
        return decimalValue().toString();
      }
    };
    for (String text : printNumber(stored)) {
      assertEquals("[1E+1000000000]", text);
    }
  }

  /** Serialization 3.1 §9: finite numbers retain their value and their established spelling. */
  @Test
  public void ordinaryNumbersRoundTrip() {
    Random random = new Random(421);
    for (int i = 0; i < 1_000; i++) {
      long integer = random.nextLong();
      for (Numeric number : List.of(Int32.parse(Long.toString(integer)),
                                    new Dec(BigDecimal.valueOf(integer, random.nextInt(25) - 12)),
                                    new Dbl(Double.longBitsToDouble(random.nextLong())),
                                    new Flt(Float.intBitsToFloat(random.nextInt())))) {
        if (!Double.isFinite(number.doubleValue())) {
          continue;
        }
        for (String json : printNumber(number)) {
          assertEquals("[" + number.stringValue() + "]", json);
          String text = json.substring(1, json.length() - 1);
          if (number instanceof Dbl) {
            assertEquals(number.doubleValue(), Double.parseDouble(text));
          } else if (number instanceof Flt) {
            assertEquals(number.floatValue(), Float.parseFloat(text));
          } else {
            assertEquals(0, number.decimalValue().compareTo(new BigDecimal(text)));
          }
        }
      }
    }
  }

  private static List<String> printNumber(Numeric number) {
    DArray array = new DArray(List.of(number));
    StringWriter output = new StringWriter();
    try (StringSerializer serializer = new StringSerializer(new PrintWriter(output))) {
      serializer.serialize(array);
    }
    StringWriter events = new StringWriter();
    SerializationHandler handler = new SerializationHandler(new PrintWriter(events));
    handler.item(array);
    handler.end();
    return List.of(output.toString(), events.toString());
  }

  @Test
  public void theHandlerOfBlocksWritesNoOtherNumbers() {
    StringWriter out = new StringWriter();
    SerializationHandler handler = new SerializationHandler(new PrintWriter(out));
    handler.item(new DArray(List.of(new Int32(1), new Dbl(1.5))));
    handler.end();
    assertEquals("[1,1.5]", out.toString());
    QueryException e = assertThrows(QueryException.class, () -> handler.item(new DArray(List.of(Dbl.NaN))));
    assertEquals("SERE0020", e.getCode().getLocalName());
  }

  private static String print(String query, boolean format) {
    StringWriter out = new StringWriter();
    try (StringSerializer serializer = new StringSerializer(new PrintWriter(out))) {
      serializer.setFormat(format);
      serializer.serialize(new Query(query).execute(new BrackitQueryContext()));
    }
    return out.toString();
  }

  /** Serialization 3.1 §2: a document node is replaced by its children, whatever they are. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "document {'x'} | x", "document {'a', 'b'} | a b", "document {()} | ''",
      "document {<!--c-->} | <!--c-->", "document {<!--c-->, <a/>, <!--d-->} | <!--c--><a/><!--d-->",
      "document {'x', <a/>, 'y'} | x<a/>y", "document {text {'a<b'}} | a&lt;b", "document {<a>b</a>} | <a>b</a>",
      "(1, document {'x'}, 2) | 1x2" })
  public void allChildrenOfADocument(String query, String expected) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    assertEquals(expected, out.toString());

    StringWriter events = new StringWriter();
    SerializationHandler handler = new SerializationHandler(new PrintWriter(events));
    handler.begin();
    try (Iter items = new Query(query).execute(new BrackitQueryContext()).iterate()) {
      for (Item item; (item = items.next()) != null;) {
        handler.item(item);
      }
    }
    handler.end();
    assertEquals(expected, events.toString());

    StringWriter json = new StringWriter();
    new Query("[(" + query + ")]").serialize(new BrackitQueryContext(), new PrintWriter(json, true));
    assertTrue(json.toString().contains(query.startsWith("(1") ? "\"x\"" : '"' + expected + '"'), json::toString);
  }

}
