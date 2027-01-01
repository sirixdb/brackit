package io.brackit.query.compiler.optimizer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryException;

/**
 * The optimizer makes joins of nested loops and one pipeline of nested FLWOR expressions, but leaves an expression in
 * parentheses alone. Random queries must have the same items with and without them (XQuery 3.1 §3.12).
 */
public class NestedLoopsTest {
  private static final int QUERIES = Integer.getInteger("brackit.randomLoops", 10_000);
  private static final long SEED = Long.getLong("brackit.randomSeed", 1);
  private static final String ERROR = "error";

  @Test
  public void parenthesesDoNotChangeTheItems() {
    int answers = 0;
    for (int i = 0; i < QUERIES; i++) {
      String query = new Generator(SEED * QUERIES + i).flwor(1 + i % 2);
      String flat = query.replace("<<", "").replace(">>", "");
      String apart = query.replace("<<", "(").replace(">>", ")");
      List<String> expected = items(apart);
      List<String> actual = items(flat);
      if (!expected.contains(ERROR) && !actual.contains(ERROR)) {
        assertEquals(expected, actual, flat);
        answers++;
      }
    }
    assertEquals(true, answers > QUERIES * 3 / 4, "only " + answers + " queries have an answer");
  }

  /** The order of groups and of equal keys is left open, so the items are compared without theirs. */
  private static List<String> items(String query) {
    StringWriter out = new StringWriter();
    try {
      new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    } catch (QueryException e) {
      return List.of(ERROR); // which of two errors is raised, or whether one is, is left open as well
    }
    List<String> items = new ArrayList<>(List.of(out.toString().split(" ")));
    items.sort(null);
    return items;
  }

  private static final class Generator {
    private final Random random;
    private final List<String> variables = new ArrayList<>();
    private int names;

    Generator(long seed) {
      random = new Random(seed);
    }

    private boolean oneOf(int n) {
      return random.nextInt(n) == 0;
    }

    private String pick(String... values) {
      return values[random.nextInt(values.length)];
    }

    private String numbers() {
      return pick("()", "(1)", "(0,1)", "(2,1)", "(2,2)", "(1,2,0)");
    }

    private String variable() {
      return variables.isEmpty() ? numbers() : variables.get(random.nextInt(variables.size()));
    }

    private String declare() {
      return "$v" + names++;
    }

    private String condition() {
      String condition = variable() + pick(" = ", " = ", " eq ", " != ", " < ") + (oneOf(4) ? "1" : variable());
      return oneOf(4) ? condition + pick(" and ", " or ") + variable() + " = " + variable() : condition;
    }

    private String aggregate(String operand) {
      return "fn:" + pick("count", "sum", "min", "max", "exists") + "(" + operand + ")";
    }

    String flwor(int depth) {
      int outer = variables.size();
      StringBuilder query = new StringBuilder();
      int clauses = 1 + random.nextInt(3);
      for (int i = 0; i < clauses; i++) {
        String name = declare();
        boolean nested = depth > 0 && oneOf(2);
        if (i == 0 || !oneOf(3)) {
          String position = oneOf(8) ? declare() : null;
          query.append("for ").append(name).append(oneOf(8) ? " allowing empty" : "");
          query.append(position == null ? "" : " at " + position);
          query.append(" in ").append(nested && oneOf(2) ? "(" + flwor(depth - 1) + ")" : numbers());
          if (position != null) {
            variables.add(position);
          }
        } else {
          query.append("let ").append(name).append(" := ").append(nested ? "<<" + flwor(depth - 1) + ">>" : numbers());
        }
        variables.add(name);
        query.append(oneOf(2) ? " where " + condition() + " " : " ");
      }
      if (oneOf(8)) {
        String name = declare();
        query.append("count ").append(name).append(' ');
        variables.add(name);
      }
      if (oneOf(4)) {
        query.append("group by ").append(variables.get(outer + random.nextInt(variables.size() - outer))).append(' ');
      } else if (oneOf(5)) {
        query.append("order by fn:count(").append(variable()).append(") ");
      }
      query.append("return ");
      if (depth > 0 && oneOf(4)) {
        query.append("<<").append(flwor(depth - 1)).append(">>");
      } else {
        query.append(oneOf(2) ? variable() : "(" + aggregate(variable()) + ", " + variable() + ")");
      }
      variables.subList(outer, variables.size()).clear();
      return query.toString();
    }
  }
}
