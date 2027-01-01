package io.brackit.query.compiler.parser;

import java.io.PrintWriter;
import java.io.StringWriter;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The literals true, false and null of JSONiq and the calls true() and false(): XQuery 3.1 §3.1.1 and the JSONiq
 * Extension to XQuery make a literal a primary expression, so that it is an operand of every operator.
 */
public class JsonLiteralTest {
  private static final String OPTION_OFF = "declare option jn:jsoniq-boolean-and-null-literals \"false\"; ";

  private static String run(String query) {
    StringWriter out = new StringWriter();
    PrintWriter writer = new PrintWriter(out);
    try {
      new Query(query).serialize(new BrackitQueryContext(), writer);
    } catch (QueryException e) {
      return e.getCode().getLocalName();
    }
    writer.flush();
    return out.toString();
  }

  /** The operators do not care whether an operand is a literal or a variable. */
  @ParameterizedTest
  @ValueSource(strings = { "eq", "ne", "lt", "le", "gt", "ge", "=", "!=", "<", "<=", ">", ">=", "and", "or", "||", "+",
      "-", "*", "div", "to", "," })
  public void literalsAreOperands(String operator) {
    String[] operands = { "true", "false", "true()", "false()", "null", "1", "\"a\"" };
    for (String left : operands) {
      for (String right : operands) {
        String expected = run("let $a := (" + left + ") let $b := (" + right + ") return ($a " + operator + " $b)");
        assertEquals(expected, run("(" + left + " " + operator + " " + right + ")"), left + operator + right);
      }
    }
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      true() eq false()                            | false
      false() lt true()                            | true
      if (false() lt true()) then 1 else 2         | 1
      true() and false()                           | false
      false or true                                | true
      null eq null                                 | true
      true eq true and false eq false              | true
      true instance of xs:boolean                  | true
      true cast as xs:string                       | true
      true() castable as xs:boolean                | true
      false treat as xs:boolean                    | false
      [true() eq false(), true, false(), null()]   | [false,true,false,null]
      {"a": true() eq true(), "b": null}           | {"a":true,"b":null}
      <a b="{true() eq true()}"/>                  | <a b="true"/>
      not(true() eq false())                       | true
      true( )                                      | true
      true (: comment :) ()                        | true
      let $t := true return $t eq false            | false
      1 eq 1 and true                              | true
      true.a                                       | ``
      true                                         | true
      true; false                                  | false
      true(1)                                      | XPST0017
      """)
  public void literalsInExpressions(String query, String expected) {
    assertEquals(expected, run(query));
  }

  /** A word that only starts like a literal, or that follows a slash, is a name. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      <a><true>1</true></a>/true                   | <true>1</true>
      <a><null>1</null></a>/null                   | <null>1</null>
      <a><true><b/></true></a>/true/b              | <b/>
      <a><true/></a>//true                         | <true/>
      <a><true-x/></a>/(true-x)                    | <true-x/>
      <a><nullable/></a>/(nullable)                | <nullable/>
      {"true": 1}.true                             | 1
      {"null": 1}.null                             | 1
      """)
  public void namesRemainNames(String query, String expected) {
    assertEquals(expected, run(query));
  }

  /** Without the literals the words are names of steps, and the calls remain the constants. */
  @Test
  public void withoutTheLiteralsOnlyTheCallsAreConstants() {
    assertEquals("<true>1</true>", run(OPTION_OFF + "<a><true>1</true></a>/(true)"));
    assertEquals("false", run(OPTION_OFF + "true() eq false()"));
    assertEquals("[true,false,null]", run(OPTION_OFF + "[true(), false(), null()]"));
  }

  /** XQuery 3.1 §3.8: a logical expression yields the conjunction of truth values, never one of its operands. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
      5 and true()                          | true
      true() and 5                          | true
      "" or false()                         | false
      false() or "a"                        | true
      () and true()                         | false
      true() and (() eq 1)                  | false
      false() or (() eq 1)                  | false
      true() and (1 = ())                   | false
      (1 instance of xs:integer) and true() | true
      ("a" castable as xs:integer) or false() | false
      true() and (1, 2)                     | FORG0006
      """)
  public void logicalExpressionsYieldABoolean(String query, String expected) {
    assertEquals(expected, run(query));
  }
}
