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
package io.brackit.query.update.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.CompileChain;
import io.brackit.query.compiler.XQ;
import io.brackit.query.compiler.analyzer.UnrelatedContent;
import io.brackit.query.compiler.optimizer.Optimizer;
import io.brackit.query.jdm.Function;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jdm.type.AtomicType;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.object.ArrayObject;
import io.brackit.query.module.Functions;
import io.brackit.query.update.UpdateList;
import io.brackit.query.update.json.op.InsertIntoArrayOp;
import io.brackit.query.update.json.op.InsertIntoRecordOp;
import io.brackit.query.update.json.op.ReplaceArrayValueOp;
import io.brackit.query.update.json.op.ReplaceRecordValueOp;
import io.brackit.query.update.op.UpdateOp;

/**
 * Content is inserted into JSON data without a search for the objects and arrays that the query changes if the compiler
 * can tell that it does not contain one. Each test of an update also checks this with the search, in an assertion of
 * the class that makes the copies.
 */
public class UnrelatedContentTest {
  private static final int QUERIES = Integer.getInteger("brackit.randomQueries", 5_000);
  private static final String DATA = "{'a': [1, {'b': [2]}], 'b': {'a': [3], 'b': {'a': []}}, 'c': 4}";

  /** One letter for each update that has content: u if it is unrelated, s if it is searched. */
  private static String marks(String query) {
    CompileChain chain = new CompileChain();
    chain.compile(query);
    StringBuilder marks = new StringBuilder();
    collect(chain.getOptimizedAST(), marks);
    return marks.toString();
  }

  private static void collect(AST node, StringBuilder marks) {
    if (hasContent(node)) {
      marks.append(node.checkProperty(UnrelatedContent.PROPERTY) ? 'u' : 's');
    }
    for (int i = 0; i < node.getChildCount(); i++) {
      collect(node.getChild(i), marks);
    }
  }

  private static boolean hasContent(AST node) {
    return node.getType() == XQ.AppendJsonExpr || node.getType() == XQ.InsertJsonExpr || node.getType()
        == XQ.ReplaceJsonExpr;
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "u | append json {'a': 1} into $$.a",
      "u | insert json {'x': {'y': [1]}} into $$", "u | replace json value of $$.a with [1, 2]",
      "u | (append json [1] into $$.a, delete json $$.b, rename json $$.c as 'd')",
      "u | for $i at $p in 1 to 9 count $c return append json {'i': $i, 'p': $p, 'c': $c, 'n': $i * 2} into $$.a",
      "u | for $r in $$.a[] where $r.x = 1 return append json {'n': string($r.n), 'i': xs:int($r.i)} into $$.b",
      "u | append json jn:parse('[1, {}]') into $$.a", "u | append json reverse(([1], [2])) into $$.a",
      "u | append json (if ($$.c) then [1] else [2]) into $$.a",
      "u | append json {'n': (for $r in $$.a[] order by $r.x where $r.y return 1)} into $$.a",
      "u | append json {'n': <a>{$$.a}</a>} into $$.a",
      "u | let $n := copy $c := <a/> modify delete node $c/b return $c return append json {'n': $n} into $$.a",
      "u | let $a := [] for $i in 1 to 3 return append json [$i] into $a",
      "u | for $a in ([], []) return append json {} into $a",
      "u | declare variable $a external; append json [1] into $a",
      "u | declare function local:f($x) as element() {<a>{$x}</a>}; append json {'x': local:f($$.b)} into $$.a",
      "u | declare function local:f($x) as xs:integer {1}; append json {'x': local:f($$)} into $$.a",
      "s | append json $$.b into $$.a", "s | append json {'x': $$.b} into $$.a",
      "s | declare variable $a external; append json [$a] into $$.a", "s | let $a := [] return append json $a into $a",
      "s | let $a := [] let $b := [{'x': $a}] return append json $b into $a",
      "s | declare variable $a := [1]; declare variable $b := [$a]; append json $b into $a",
      "s | let $a := [[1]] return append json $a[0] into $a[0]",
      "s | let $a := [] return append json (if (true()) then $a else 1) into $a",
      "s | let $a := [] return append json (if (true()) then 1 else $a) into $a",
      "su | let $a := [] let $b := [1] return (append json $b into $$.a, append json [2] into $b)",
      "s | append json $$.a[?$$ instance of array()] into $$.a",
      "s | declare function local:f($x) {$x}; append json {'x': local:f($$)} into $$.a",
      "s | declare %updating function local:f($x) {append json {'a': 1} into $x}; local:f($$.a)",
      "s | declare context item := [1]; append json [1] into $$",
      "s | let $f := function() {1} return append json {'f': $f()} into $$.a",
      "ss | let $b := [] let $n := copy $c := <a/> modify append json $$.a into $b return 1 return append json [1] into $$.a",
      "ss | declare variable $a := []; declare %updating function local:f() {append json [1] into $a}; (local:f(), append json [1] into $$.a)" })
  public void marks(String marks, String query) {
    assertEquals(marks, marks(query), query);
  }

  /** A built-in function returns atomic items if its signature says so, which the compiler relies on. */
  @Test
  public void builtInFunctionsReturnWhatTheyDeclare() {
    String[] args = { "()", "1", "'a'", "'[1]'", "[1]", "{'a': [1]}", "([1], 2)", "<a/>", "true()" };
    int answers = 0;
    new CompileChain(); // adds some of the functions
    for (Map.Entry<QNm, Function[]> functions : List.copyOf(new Functions().getPredefinedFunctions().entrySet())) {
      for (Function function : functions.getValue()) {
        int arity = function.getSignature().getParams().length;
        if (function.getSignature().getResultType().getItemType() instanceof AtomicType && arity > 0 && arity < 4
            && !functions.getKey()
                         .toString()
                         .matches("io:.*|.*:(store|load|doc|collection|drop|create|mkdir|eval|silent|exists)")) {
          for (int i = 0; i < Math.pow(args.length, arity); i += arity == 3 ? 7 : 1) {
            List<String> chosen = new ArrayList<>();
            for (int j = 0, rest = i; j < arity; j++, rest /= args.length) {
              chosen.add(args[rest % args.length]);
            }
            String query = functions.getKey() + "(" + String.join(", ", chosen) + ") instance of xs:anyAtomicType*";
            String answer = run(query, new CompileChain());
            assertFalse(answer.startsWith("false"), query);
            answers += answer.startsWith("true") ? 1 : 0;
          }
        }
      }
    }
    assertTrue(answers > 500, "only " + answers + " answers");
  }

  /** With and without the marks, each query leaves the same data, and no data that contains itself. */
  @Test
  public void marksDoNotChangeTheResult() {
    int unrelated = 0;
    int searched = 0;
    int applied = 0;
    for (int seed = 0; seed < QUERIES; seed++) {
      String query = new Generator(seed).query();
      String marks = marks(query);
      String result = run(query, new CompileChain());
      assertEquals(run(query, new WithoutMarks()), result, query);
      unrelated += (int) marks.chars().filter(c -> c == 'u').count();
      searched += (int) marks.chars().filter(c -> c == 's').count();
      applied += result.startsWith("{") ? 1 : 0;
    }
    assertTrue(Math.min(Math.min(unrelated, searched), applied) > QUERIES / 10,
               unrelated + " " + searched + " " + applied);
  }

  /** The data after the query, or the code of its error. */
  private static String run(String query, CompileChain chain) {
    BrackitQueryContext ctx = new BrackitQueryContext();
    Item data = (Item) new Query(DATA).execute(new BrackitQueryContext());
    ctx.setContextItem(data);
    ctx.bind(new QNm("e"), new Query("[5, {'a': []}]").execute(new BrackitQueryContext()));
    StringWriter out = new StringWriter();
    try {
      new Query(chain, query).serialize(ctx, new PrintWriter(out));
      ctx = new BrackitQueryContext();
      ctx.setContextItem(data);
      new Query("$$").serialize(ctx, new PrintWriter(out));
      return out.toString();
    } catch (QueryException e) {
      return e.getCode().toString();
    } catch (AssertionError e) {
      throw new AssertionError(query, e);
    }
  }

  private static final class WithoutMarks extends CompileChain {
    @Override
    protected Optimizer getOptimizer(Map<QNm, Str> options) {
      Optimizer optimizer = super.getOptimizer(options);
      return new Optimizer() {
        @Override
        public List<io.brackit.query.compiler.optimizer.Stage> getStages() {
          return optimizer.getStages();
        }

        @Override
        public AST optimize(io.brackit.query.module.StaticContext sctx, AST ast) {
          remove(ast);
          return optimizer.optimize(sctx, ast);
        }
      };
    }

    private static void remove(AST node) {
      if (hasContent(node)) {
        node.delProperty(UnrelatedContent.PROPERTY);
      }
      for (int i = 0; i < node.getChildCount(); i++) {
        remove(node.getChild(i));
      }
    }
  }

  private static final class Generator {
    private final Random random;
    private final List<String> variables = new ArrayList<>(List.of("$$", "$e"));
    private int names;

    Generator(long seed) {
      random = new Random(seed);
    }

    private String pick(String... choices) {
      return choices[random.nextInt(choices.length)];
    }

    private String variable() {
      return variables.get(random.nextInt(variables.size()));
    }

    String query() {
      StringBuilder query = new StringBuilder("declare variable $e external; ");
      for (int i = random.nextInt(2); i > 0; i--) {
        String name = "$g" + names++;
        query.append("declare variable ").append(name).append(" := ").append(value(2)).append("; ");
        variables.add(name);
      }
      if (random.nextInt(4) == 0) {
        query.append("declare function local:f($p) ")
             .append(pick("", "as xs:integer "))
             .append("{")
             .append(pick("$p", "[$p]", "{'p': 1}", "1"))
             .append("}; ");
      }
      boolean function = query.indexOf("local:f") > 0;
      for (int i = random.nextInt(4); i > 0; i--) {
        String name = "$v" + names++;
        String value = function && random.nextInt(3) == 0 ? "local:f(" + value(1) + ")" : value(2);
        query.append(pick("let " + name + " := ", "for " + name + " in ")).append(value).append(" ");
        variables.add(name);
      }
      boolean flwor = query.indexOf("$v") > 0;
      if (flwor && random.nextInt(5) == 0) {
        query.append("let $n := copy $c := <a/> modify (").append(update()).append(") return 1 ");
      }
      query.append(query.indexOf("$n") > 0 || flwor ? "return (" : "(").append(update());
      for (int i = random.nextInt(3); i > 0; i--) {
        query.append(", ").append(update());
      }
      return query.append(")").toString();
    }

    private String path() {
      String path = variable();
      for (int i = random.nextInt(3); i > 0; i--) {
        path += pick(".a", ".b", "[0]", "[1]", "[-1]");
      }
      return path;
    }

    private String update() {
      String target = random.nextInt(5) == 0 ? value(1) : path();
      return switch (random.nextInt(6)) {
        case 0, 1 -> "append json " + value(2) + " into " + target;
        case 2 -> "insert json " + value(2) + " into " + target + pick("", " at position 0");
        case 3 -> "insert json {'k" + names++ + "': " + value(2) + "} into " + target;
        case 4 -> "replace json value of " + path() + pick(".a", "[0]") + " with " + value(2);
        default -> "delete json " + path() + pick(".a", "[0]");
      };
    }

    private String value(int depth) {
      if (depth == 0) {
        return pick(path(), path(), "1", "[]", "{'a': []}", "[[1], 2]");
      }
      int d = depth - 1;
      return switch (random.nextInt(10)) {
        case 0, 1 -> path();
        case 2 -> "[" + value(d) + "]";
        case 3 -> "[" + value(d) + ", " + value(d) + "]";
        case 4 -> "{'a': " + value(d) + ", 'b': " + value(d) + "}";
        case 5 -> "(if (" + path() + " instance of array()) then " + value(d) + " else " + value(d) + ")";
        case 6 -> "reverse((" + value(d) + ", " + value(d) + "))";
        case 7 -> "(" + value(d) + ")[?" + pick("true()", "$$ instance of object()", "$$.a") + "]";
        case 8 -> "(for $i in (" + value(d) + ") let $j := " + value(d) + " return " + pick("$i",
                                                                                            "$j",
                                                                                            "[$i, $j]",
                                                                                            "count($i)") + ")";
        default -> pick("[1]",
                        "{}",
                        "jn:parse('[{\"a\": 1}]')",
                        "(" + value(d) + "){a}",
                        "([1, 2, 3])[0:2]",
                        "(" + value(d) + ")[0:1]");
      };
    }
  }

  /** The tests run with assertions, so that a wrong mark fails in each of them. */
  @Test
  public void aWrongMarkIsNoticed() {
    Array array = (Array) new Query("[[1], {'a': 1}]").execute(new BrackitQueryContext());
    Object object = (Object) array.at(1);
    DArray content = new DArray(List.of(array, object));
    QNm name = new QNm("a");
    for (UpdateOp op : List.of(InsertIntoArrayOp.ofUnrelated(array, content, 0),
                               ReplaceArrayValueOp.ofUnrelated(array, 0, content),
                               ReplaceRecordValueOp.ofUnrelated(object, name, content),
                               new InsertIntoRecordOp(object,
                                                      new ArrayObject(new QNm[] { new QNm("b") },
                                                                      new Sequence[] { content }),
                                                      true))) {
      UpdateList updates = new UpdateList();
      updates.append(op);
      assertThrows(AssertionError.class, updates::apply, op.toString());
    }
  }
}
