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
package io.brackit.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Function;
import io.brackit.query.module.Functions;

/**
 * XQuery 3.1 §2.3: a query has an answer or raises an error with a code. Small random queries of most expressions and
 * built-in functions, with operands of all types, must neither end in another exception nor in an internal error.
 * <p>
 * The seed is fixed. <code>-Dbrackit.randomQueries=1000000 -Dbrackit.randomSeed=1</code> searches further.
 */
public class RandomQueryTest {
  private static final int QUERIES = Integer.getInteger("brackit.randomQueries", 20_000);
  private static final long SEED = Long.getLong("brackit.randomSeed", 42);

  /** Functions that reach outside of the query, or whose answer is not worth a comparison. */
  private static final String EXCLUDED = "io:.*|bit:(drop|create|mkdir|store|load|eval|silent|exists).*"
      + "|.*:(store|load|write|drop|doc|collection|uri-collection|unparsed|trace|environment|available|json-doc|open|delete).*";

  private static final List<String[]> FUNCTIONS = functions();

  private static List<String[]> functions() {
    List<String[]> functions = new ArrayList<>();
    new Functions().getPredefinedFunctions().forEach((name, signatures) -> {
      if (!name.toString().matches(EXCLUDED)) {
        for (Function function : signatures) {
          functions.add(new String[] { name.toString(), "" + function.getSignature().getParams().length });
        }
      }
    });
    functions.sort((a, b) -> (a[0] + a[1]).compareTo(b[0] + b[1]));
    return functions;
  }

  @Test
  public void queriesAnswerOrRaiseAnErrorWithACode() {
    List<String> failures = new ArrayList<>();
    int answers = 0;
    for (int i = 0; i < QUERIES; i++) {
      String query = new Generator(SEED * QUERIES + i).query();
      try {
        new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(new StringWriter()));
        answers++;
      } catch (QueryException e) {
        if (isInternal(e)) {
          failures.add(e + "\n  " + query);
        }
      } catch (RuntimeException | StackOverflowError e) {
        failures.add(e + "\n  " + query);
      }
    }
    failures.sort((a, b) -> Integer.compare(a.length(), b.length()));
    assertEquals(List.of(), failures.subList(0, Math.min(5, failures.size())), failures.size() + " queries failed");
    assertTrue(answers > QUERIES / 10, "only " + answers + " queries have an answer");
  }

  private static boolean isInternal(QueryException e) {
    QNm code = e.getCode();
    if (code.getLocalName().isEmpty() || code.getLocalName().matches("BIDY000.*|BIST.*")) {
      return true;
    }
    return e.getMessage()
            .matches("(?s)[a-z]+:[A-Z0-9]+: (null|Index \\d+ out of bounds.*|Cannot invoke .*|class .* cannot be cast.*)");
  }

  private static final class Generator {
    private final Random random;
    private final List<String> variables = new ArrayList<>();
    private int names;

    Generator(long seed) {
      random = new Random(seed);
    }

    String query() {
      String body = expr(1 + random.nextInt(3));
      if (!body.contains("local:f(")) {
        return body;
      }
      variables.add("$p");
      variables.add("$q");
      String function = expr(1 + random.nextInt(2)).replace("local:f(", "concat(");
      return "declare function local:f($p" + asType() + ", $q" + asType() + ")" + asType() + " {" + function + "}; "
          + body;
    }

    private String pick(String... choices) {
      return choices[random.nextInt(choices.length)];
    }

    private String type() {
      return pick("xs:integer",
                  "xs:string",
                  "xs:double",
                  "xs:decimal",
                  "xs:boolean",
                  "xs:date",
                  "xs:untypedAtomic",
                  "xs:QName",
                  "xs:dayTimeDuration",
                  "xs:anyURI",
                  "xs:hexBinary",
                  "xs:int",
                  "xs:token");
    }

    private String sequenceType() {
      return pick(type(),
                  "item()",
                  "node()",
                  "element(a)",
                  "text()",
                  "attribute()",
                  "document-node()",
                  "array()",
                  "object()",
                  "function(*)",
                  "json-item()") + pick("", "?", "*", "+");
    }

    private String asType() {
      return random.nextInt(3) == 0 ? " as " + sequenceType() : "";
    }

    private String operand() {
      if (!variables.isEmpty() && random.nextInt(3) == 0) {
        return variables.get(random.nextInt(variables.size()));
      }
      return switch (random.nextInt(4)) {
        case 0 -> pick("1",
                       "0",
                       "(-1)",
                       "2.5",
                       "1e0",
                       "4294967296",
                       "xs:double('NaN')",
                       "xs:float('1.5')",
                       "true()",
                       "null");
        case 1 -> pick("xs:date('32767-12-31')",
                       "xs:dateTime('-0001-01-01T00:00:00Z')",
                       "xs:dayTimeDuration('-P2147483647DT1S')",
                       "xs:yearMonthDuration('P32767Y')",
                       "xs:decimal('99999999999999999999.5')",
                       "'4294967296-01-01'",
                       "'a'",
                       "''",
                       "'x y'",
                       "xs:untypedAtomic('1')",
                       "xs:QName('a')",
                       "xs:anyURI('u')",
                       "xs:hexBinary('0A')",
                       "xs:date('2020-01-01')",
                       "xs:time('01:00:00')",
                       "xs:dayTimeDuration('PT1H')",
                       "xs:yearMonthDuration('P1Y')");
        case 2 -> pick("<a/>",
                       "<a b='1'>x<c/></a>",
                       "<a><b>1</b><b>2</b></a>",
                       "text {'t'}",
                       "attribute b {1}",
                       "comment {'c'}",
                       "processing-instruction p {'v'}",
                       "document {<a/>}",
                       "function($x) {$x}",
                       "function() {1}",
                       "concat(?, 'z')");
        default -> pick("()",
                        "{}.a",
                        "[1, 2]",
                        "[]",
                        "[[1], {'a': 2}]",
                        "{'a': 1}",
                        "{}",
                        "{'a': [1, {'b': 2}], 'b': null}",
                        "(1, 2, 3)",
                        "('a', 1)",
                        "(<a/>, <b/>)",
                        "({'a': 1}, {'a': 2})",
                        "(1 to 3)");
      };
    }

    private String expr(int depth) {
      if (depth <= 0) {
        return operand();
      }
      int d = depth - 1;
      return switch (random.nextInt(8)) {
        case 0 -> operator(d);
        case 1 -> flwor(d);
        case 2 -> access(d);
        case 3 -> constructor(d);
        case 4 -> typeExpr(d);
        case 5 -> control(d);
        case 6 -> update(d);
        default -> call(d);
      };
    }

    private String operator(int d) {
      return switch (random.nextInt(6)) {
        case 0 -> "(" + expr(d) + ", " + expr(d) + ")";
        case 1 -> "(" + expr(d) + " " + pick("+", "-", "*", "div", "idiv", "mod", "||") + " " + expr(d) + ")";
        case 2 -> "(" + expr(d) + " " + pick("eq", "ne", "lt", "ge", "=", "!=", "<", ">=", "is", "<<") + " " + expr(d)
            + ")";
        case 3 -> "(" + expr(d) + " " + pick("and", "or", "union", "intersect", "except") + " " + expr(d) + ")";
        case 4 -> "(" + pick("1", "-1", "()", "'a'", "null", "1.5") + " to " + pick("3", "1", "()", "'a'", "<a>2</a>")
            + ")";
        default -> "(-" + expr(d) + ")";
      };
    }

    /** An expression after which the variables that it may use are out of scope. */
    private String scoped(int d, String... names) {
      variables.addAll(List.of(names));
      String expr = expr(d);
      variables.subList(variables.size() - names.length, variables.size()).clear();
      return expr;
    }

    private String flwor(int d) {
      String x = "$v" + names++;
      String y = "$v" + names++;
      String source = expr(d);
      return switch (random.nextInt(9)) {
        case 0 -> "(let " + x + asType() + " := " + source + " return " + scoped(d, x) + ")";
        case 1 -> "(for " + x + asType() + pick("", " allowing empty") + " at " + y + " in " + source + " where "
            + scoped(d, x, y) + " return " + scoped(d, x, y) + ")";
        case 2 -> "(for " + x + " in " + source + " order by " + scoped(d, x) + pick("",
                                                                                     " descending",
                                                                                     " empty greatest") + " return "
            + scoped(d, x) + ")";
        case 3 -> "(for " + x + " in " + source + " let " + y + " := " + scoped(d, x) + " group by " + y + " return "
            + scoped(d, x, y) + ")";
        case 4 -> "(for " + x + " in " + source + " let " + y + " := " + scoped(0, x) + " group by " + y + " return "
            + pick("count", "fn:count", "fn:sum", "fn:min", "fn:avg") + "(" + x + pick("", ", " + expr(0)) + "))";
        case 5 -> "(for " + x + " in " + source + " for " + y + " in " + expr(0) + " where " + x + pick(" eq ",
                                                                                                        " = ",
                                                                                                        " lt ") + y
            + " return " + scoped(d, x, y) + ")";
        case 6 -> "(for " + x + " in " + source + " let " + y + " := (for $z in " + scoped(0, x) + " where $z = " + x
            + " return " + scoped(0, x, "$z") + ") return " + pick("count", "fn:sum", "fn:max") + "(" + y + "))";
        case 7 -> "(for " + x + " in " + source + " count " + y + " return " + scoped(d, x, y) + ")";
        default -> "(" + pick("some ", "every ") + x + asType() + " in " + source + " satisfies " + scoped(d, x) + ")";
      };
    }

    private String access(int d) {
      String source = expr(d);
      return switch (random.nextInt(7)) {
        case 0 -> source + pick(".a", "..b", ".(" + expr(0) + ")");
        case 1 -> source + "[" + expr(d) + "]";
        case 2 -> source + "[?" + pick("position() = ", "last() = ", "$$ = ", "") + expr(d) + "]";
        case 3 -> source + "{" + pick("a", "'a'", "0", expr(d)) + pick("", ",b", "," + expr(d)) + "}";
        case 4 -> source + "[" + pick("", "1", "-1", expr(0)) + ":" + pick("", "2", expr(0)) + pick("",
                                                                                                    ":2",
                                                                                                    ":-1",
                                                                                                    ":0") + "]";
        case 5 -> source + pick("/", "//") + pick("a",
                                                  "*",
                                                  "@b",
                                                  "node()",
                                                  "text()",
                                                  "..",
                                                  ".",
                                                  "ancestor::*",
                                                  "self::node()");
        default -> source + pick("/", "//") + pick("following-sibling::*",
                                                   "preceding::node()",
                                                   "b[?last()]",
                                                   "string()",
                                                   expr(d));
      };
    }

    private String constructor(int d) {
      String content = expr(d);
      return switch (random.nextInt(7)) {
        case 0 -> "[" + content + pick("", ", " + expr(d), ", =" + expr(d)) + "]";
        case 1 -> "{" + pick("'a'", "'k'", expr(d)) + ": " + content + pick("", ", 'z': " + expr(d), ", " + expr(d))
            + "}";
        case 2 -> "<e>{" + content + "}" + pick("", "x", "<f/>", "{" + expr(d) + "}") + "</e>";
        case 3 -> "<e f='{" + content + "}'/>";
        case 4 -> "element {" + expr(d) + "} {" + content + "}";
        case 5 -> pick("attribute", "processing-instruction") + " {" + expr(d) + "} {" + content + "}";
        default -> pick("text", "comment", "document", "processing-instruction p") + " {" + content + "}";
      };
    }

    private String typeExpr(int d) {
      String source = expr(d);
      return switch (random.nextInt(4)) {
        case 0 -> "(" + source + " instance of " + sequenceType() + ")";
        case 1 -> "(" + source + " treat as " + sequenceType() + ")";
        default -> "(" + source + pick(" cast as ", " castable as ") + type() + pick("", "?") + ")";
      };
    }

    private String control(int d) {
      String source = expr(d);
      String x = "$v" + names++;
      return switch (random.nextInt(4)) {
        case 0 -> "(if (" + source + ") then " + expr(d) + " else " + expr(d) + ")";
        case 1 -> "(try {" + source + "} catch * {" + pick("$err:code", "$err:value", "$err:description", expr(d))
            + "})";
        case 2 -> "(switch (" + source + ") case " + expr(d) + " return " + expr(d) + " default return " + expr(d)
            + ")";
        default -> "(typeswitch (" + source + ") case " + x + " as " + sequenceType() + " return " + scoped(d, x)
            + " case " + sequenceType() + " return " + expr(d) + " default return " + expr(d) + ")";
      };
    }

    private String update(int d) {
      String x = "$v" + names++;
      variables.add(x);
      String update = updates(x, d);
      variables.removeLast();
      return random.nextBoolean()
          ? "(copy " + x + " := " + expr(d) + " modify " + update + " return " + x + ")"
          : "(let " + x + " := " + expr(d) + " return " + update + ")";
    }

    private String updates(String x, int d) {
      String target = pick(x, x, x + "/a", x + "/@b", x + ".a", x + "[0]", expr(d));
      String entry = pick(x + ".a", x + ".b", x + "[0]", x + "[1]", x + "[" + expr(0) + "]");
      String content = expr(d);
      return switch (random.nextInt(11)) {
        case 0 -> "insert node " + content + pick(" into ", " before ", " after ", " as first into ", " as last into ")
            + target;
        case 1 -> "delete node " + target;
        case 2 -> "replace node " + target + " with " + content;
        case 3 -> "replace value of node " + target + " with " + content;
        case 4 -> "rename node " + target + " as " + content;
        case 5 -> "insert json " + content + " into " + target + pick("", " at position " + expr(0));
        case 6 -> "append json " + content + " into " + target;
        case 7 -> "delete json " + entry;
        case 8 -> "replace json value of " + entry + " with " + content;
        case 9 -> "rename json " + entry + " as " + expr(0);
        default -> "(" + updates(x, d) + ", " + updates(x, d) + ")";
      };
    }

    private String call(int d) {
      String x = "$v" + names++;
      int kind = random.nextInt(8);
      if (kind == 0) {
        return "local:f(" + expr(0) + ", " + expr(0) + ")";
      } else if (kind == 1) {
        return "(" + expr(d) + ")(" + pick("", expr(d), expr(d) + ", " + expr(d)) + ")";
      } else if (kind == 2) {
        return "(function(" + x + asType() + ")" + asType() + " {" + scoped(d, x) + "})(" + expr(d) + ")";
      }
      String[] function = FUNCTIONS.get(random.nextInt(FUNCTIONS.size()));
      StringBuilder call = new StringBuilder(function[0]).append('(');
      for (int i = 0, arity = Integer.parseInt(function[1]); i < arity; i++) {
        call.append(i == 0 ? "" : ", ").append(random.nextInt(20) == 0 ? "?" : expr(random.nextInt(3) == 0 ? d : 0));
      }
      return call.append(')').toString();
    }
  }
}
