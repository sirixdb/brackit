package io.brackit.query.expr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.ErrorCode;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.atomic.Str;
import io.brackit.query.jdm.Axis;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.Stream;
import io.brackit.query.jdm.node.Node;

/**
 * XQuery 3.1 §3.3.2.1 (axes), §3.5.3 (node comparisons) and XDM 3.1 §2.4 (document order), compared with a list of all
 * nodes in document order with their parents. The trees are documents with comments and processing instructions beside
 * the root element, and elements without a document.
 */
public class AxesTest {
  private static final int TREES = 60;

  /** All nodes of a tree in document order; the parent is an index, -1 for the root. */
  private record Model(List<Node<?>> nodes, List<Integer> parents) {
    static Model of(Node<?> root) {
      Model model = new Model(new ArrayList<>(), new ArrayList<>());
      model.add(root, -1);
      return model;
    }

    private void add(Node<?> node, int parent) {
      int index = nodes.size();
      nodes.add(node);
      parents.add(parent);
      try (Stream<? extends Node<?>> attributes = node.getAttributes()) {
        for (Node<?> attribute; (attribute = attributes.next()) != null;) {
          nodes.add(attribute);
          parents.add(index);
        }
      }
      for (Node<?> child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
        add(child, index);
      }
    }

    boolean isAttribute(int node) {
      return nodes.get(node).getKind() == Kind.ATTRIBUTE;
    }

    boolean isAncestor(int ancestor, int node) {
      int parent = parents.get(node);
      return parent >= 0 && (parent == ancestor || isAncestor(ancestor, parent));
    }

    /** Whether the axis has the node, seen from the context node. */
    boolean has(Axis axis, int context, int node) {
      boolean siblings = !isAttribute(context) && !isAttribute(node) && parents.get(context) >= 0 && parents.get(
                                                                                                                 context)
                                                                                                            .equals(parents.get(node));
      return switch (axis) {
        case SELF -> node == context;
        case PARENT -> node == parents.get(context);
        case CHILD -> parents.get(node) == context && !isAttribute(node);
        case ATTRIBUTE -> parents.get(node) == context && isAttribute(node);
        case ANCESTOR -> isAncestor(node, context);
        case ANCESTOR_OR_SELF -> node == context || isAncestor(node, context);
        case DESCENDANT -> isAncestor(context, node) && !isAttribute(node);
        case DESCENDANT_OR_SELF -> node == context || isAncestor(context, node) && !isAttribute(node);
        case FOLLOWING -> node > context && !isAncestor(context, node) && !isAttribute(node);
        case PRECEDING -> node < context && !isAncestor(node, context) && !isAttribute(node);
        case FOLLOWING_SIBLING -> siblings && node > context;
        case PRECEDING_SIBLING -> siblings && node < context;
        default -> throw new IllegalArgumentException(axis.toString());
      };
    }

    List<Integer> select(Predicate<Integer> condition) {
      List<Integer> result = new ArrayList<>();
      for (int i = 0; i < nodes.size(); i++) {
        if (condition.test(i)) {
          result.add(i);
        }
      }
      return result;
    }

    int indexOf(Item node) {
      for (int i = 0; i < nodes.size(); i++) {
        if (nodes.get(i) == node) {
          return i;
        }
      }
      return -1;
    }
  }

  private static final List<Accessor> ACCESSORS = List.of(Accessor.SELF,
                                                          Accessor.PARENT,
                                                          Accessor.CHILD,
                                                          Accessor.ATTRIBUTE,
                                                          Accessor.ANCESTOR,
                                                          Accessor.ANCESTOR_OR_SELF,
                                                          Accessor.DESCENDANT,
                                                          Accessor.DESCENDANT_OR_SELF,
                                                          Accessor.FOLLOWING,
                                                          Accessor.PRECEDING,
                                                          Accessor.FOLLOWING_SIBLING,
                                                          Accessor.PRECEDING_SIBLING);

  private static String content(Random random, int depth) {
    StringBuilder content = new StringBuilder();
    boolean text = false; // adjacent texts would become one
    for (int i = random.nextInt(4); i > 0; i--) {
      int kind = random.nextInt(depth > 0 ? 6 : 3);
      if (kind == 0 && text) {
        continue;
      }
      text = kind == 0;
      content.append(switch (kind) {
        case 0 -> "t";
        case 1 -> "<!--c-->";
        case 2 -> "<?p x?>";
        default -> element(random, depth - 1);
      });
    }
    return content.toString();
  }

  private static String element(Random random, int depth) {
    String name = random.nextBoolean() ? "a" : "b";
    String attributes = List.of("", " i='1'", " i='1' j='2'").get(random.nextInt(3));
    return "<" + name + attributes + ">" + content(random, depth) + "</" + name + ">";
  }

  private static String beside(Random random) {
    return List.of("", "<!--c-->,", "<?p x?>,", "<!--c-->,<?p x?>,").get(random.nextInt(4));
  }

  private static void forEachTree(Consumer<Model> check) {
    Random random = new Random(3);
    for (int i = 0; i < TREES; i++) {
      String element = element(random, 3);
      String query = i % 3 == 0 ? element : "document {" + beside(random) + element + "," + beside(random) + "()}";
      check.accept(Model.of((Node<?>) new Query(query).evaluate(new BrackitQueryContext())));
    }
  }

  private static List<Integer> answer(Model model, String query, int... variables) {
    QueryContext ctx = new BrackitQueryContext();
    ctx.bind(new QNm("x"), model.nodes().get(variables[0]));
    if (variables.length > 1) {
      ctx.bind(new QNm("y"), model.nodes().get(variables[1]));
    }
    String declarations = "declare variable $x external; " + (variables.length > 1
        ? "declare variable $y external; "
        : "");
    List<Integer> result = new ArrayList<>();
    Sequence sequence = new Query(declarations + query).evaluate(ctx);
    if (sequence != null) {
      try (Iter items = sequence.iterate()) {
        for (Item item; (item = items.next()) != null;) {
          result.add(model.indexOf(item));
        }
      }
    }
    return result;
  }

  @Test
  public void theAbbreviatedParentStepFindsEveryKindOfParent() {
    forEachTree(model -> {
      for (int i = 0; i < model.nodes().size(); i++) {
        int context = i;
        List<Integer> parent = model.select(node -> model.has(Axis.PARENT, context, node));
        assertEquals(parent, answer(model, "$x/..", context));
        assertEquals(parent, answer(model, "$x/parent::node()", context));
        List<Integer> parents = model.select(node -> !parent.isEmpty() && model.has(Axis.PARENT, parent.get(0), node));
        assertEquals(parents, answer(model, "$x/../..", context));
      }
    });
  }

  @Test
  public void nodeComparisonsFollowDocumentOrder() {
    forEachTree(model -> {
      for (int i = 0; i < model.nodes().size(); i++) {
        for (int j = 0; j < model.nodes().size(); j++) {
          Node<?> left = model.nodes().get(i);
          Node<?> right = model.nodes().get(j);
          assertEquals(Integer.signum(i - j), Integer.signum(left.cmp(right)), left + " and " + right);
          assertEquals(i < j, compare(NodeCmpExpr.NodeCmp.Preceding, left, right), left + " << " + right);
          assertEquals(i > j, compare(NodeCmpExpr.NodeCmp.Following, left, right), left + " >> " + right);
          assertEquals(i == j, compare(NodeCmpExpr.NodeCmp.Is, left, right), left + " is " + right);
        }
      }
    });
  }

  private static boolean compare(NodeCmpExpr.NodeCmp comparison, Node<?> left, Node<?> right) {
    return comparison.compare(null, left, right).bool;
  }

  @Test
  public void nodesOfDifferentTreesHaveOneOrder() {
    String query = "let $a := <a i='1'/> let $b := <b/> return (($a << $b) = ($a/@i << $b), ($a << $b) != ($b << $a), "
        + "($a << $b) = ($b >> $a), $a << $a/@i, $a/@i >> $a, $a << $a)";
    assertEquals("true true true true true false", serialize(query));
  }

  @Test
  public void documentOrderHoldsAfterUpdates() {
    Random random = new Random(4);
    for (int i = 0; i < TREES; i++) {
      Node<?> root = (Node<?>) new Query(element(random, 2)).evaluate(new BrackitQueryContext());
      for (int j = 0; j < 40; j++) {
        List<Node<?>> nodes = Model.of(root).nodes();
        Node<?> node = nodes.get(random.nextInt(nodes.size()));
        boolean inner = node != root && node.getKind() != Kind.ATTRIBUTE;
        QNm name = new QNm("n" + j);
        switch (random.nextInt(6)) {
          case 0, 1 -> {
            if (inner) {
              node.insertBefore(Kind.ELEMENT, name, null);
            }
          }
          case 2, 3 -> {
            if (inner) {
              node.insertAfter(Kind.ELEMENT, name, null);
            }
          }
          case 4 -> {
            if (node.getKind() == Kind.ELEMENT) {
              node.prepend(Kind.ELEMENT, name, null);
              node.setAttribute(name, new Str("v"));
            }
          }
          default -> {
            if (node != root && random.nextInt(3) == 0) {
              node.delete();
            }
          }
        }
      }
      List<Node<?>> nodes = Model.of(root).nodes();
      for (int j = 0; j < nodes.size(); j++) {
        for (int k = 0; k < nodes.size(); k++) {
          assertEquals(Integer.signum(j - k), Integer.signum(nodes.get(j).cmp(nodes.get(k))));
        }
      }
    }
  }

  @Test
  public void axesHaveTheNodesOfTheModel() {
    forEachTree(model -> {
      for (int i = 0; i < model.nodes().size(); i++) {
        int context = i;
        for (Accessor accessor : ACCESSORS) {
          Axis axis = accessor.getAxis();
          List<Integer> expected = model.select(node -> model.has(axis, context, node));
          List<Integer> actual = new ArrayList<>();
          try (Stream<? extends Node<?>> stream = accessor.performStep(model.nodes().get(context))) {
            for (Node<?> node; (node = stream.next()) != null;) {
              actual.add(model.indexOf(node));
            }
          }
          assertEquals(expected, actual, axis + " of " + model.nodes().get(context));
          assertEquals(expected,
                       model.select(node -> axis.check(model.nodes().get(node), model.nodes().get(context))),
                       "check of " + axis + " of " + model.nodes().get(context));
        }
      }
    });
  }

  @Test
  public void pathsCountReverseAxesBackwards() {
    forEachTree(model -> {
      for (int i = 0; i < model.nodes().size(); i++) {
        int context = i;
        for (Accessor accessor : ACCESSORS) {
          Axis axis = accessor.getAxis();
          String step = "$x/" + axis.name().toLowerCase(Locale.ROOT).replace('_', '-') + "::node()";
          List<Integer> expected = model.select(node -> model.has(axis, context, node));
          assertEquals(expected, answer(model, step, context), step);
          int first = axis.isForward() ? 0 : expected.size() - 1;
          assertEquals(expected.isEmpty() ? expected : List.of(expected.get(first)),
                       answer(model, step + "[?1]", context),
                       step + "[?1]");
        }
      }
    });
  }

  @Test
  public void pathsReturnEachNodeOnceInDocumentOrder() {
    Random random = new Random(5);
    forEachTree(model -> {
      for (int i = 0; i < 80; i++) {
        int first = random.nextInt(model.nodes().size());
        int second = random.nextInt(model.nodes().size());
        List<Integer> expected = List.of(first);
        StringBuilder path = new StringBuilder("$x");
        if (random.nextInt(3) == 0) {
          path = new StringBuilder("($x, $y)");
          expected = List.of(first, second);
        }
        if (random.nextInt(4) == 0) {
          // the context item, of which the compiler knows that it is one node
          expected = List.of(first);
          path = new StringBuilder("$x/($$");
        }
        boolean inner = path.indexOf("($$") > 0;
        for (int j = random.nextInt(4); j >= 0; j--) {
          Axis axis = ACCESSORS.get(random.nextInt(ACCESSORS.size())).getAxis();
          String predicate = List.of("", "", "[?1]", "[?last()]").get(random.nextInt(4));
          TreeSet<Integer> selected = new TreeSet<>();
          for (int context : expected) {
            List<Integer> nodes = model.select(node -> model.has(axis, context, node));
            if (!predicate.isEmpty() && !nodes.isEmpty()) {
              nodes = List.of(nodes.get(axis.isForward() == predicate.equals("[?1]") ? 0 : nodes.size() - 1));
            }
            selected.addAll(nodes);
          }
          expected = List.copyOf(selected);
          path.append("/").append(axis.name().toLowerCase(Locale.ROOT).replace('_', '-')).append("::node()");
          path.append(predicate);
          if (!inner && random.nextInt(4) == 0) {
            // the rest of the path starts with the value of a variable
            path.insert(0, "let $p := ").append(" return $p");
          }
        }
        assertEquals(expected, answer(model, path + (inner ? ")" : ""), first, second), path.toString());
      }
    });
  }

  /** XQuery 3.1 §3.3: a slash alone selects the document node; before "<" it must be the start of a path. */
  @Test
  public void aSlashAloneSelectsTheDocumentNode() {
    forEachTree(model -> {
      for (int i = 0; i < model.nodes().size(); i++) {
        int context = i;
        if (model.nodes().get(0).getKind() == Kind.DOCUMENT) {
          assertEquals(List.of(0), answer(model, "$x/(/)", context));
          assertEquals(List.of(0, context), answer(model, "$x/(/), $x", context));
        } else {
          QueryException error = assertThrows(QueryException.class, () -> answer(model, "$x/(/)", context));
          assertEquals(ErrorCode.ERR_DYNAMIC_TYPE_DOES_NOT_MATCH_TREAT_TYPE, error.getCode());
        }
      }
    });
    QueryException error = assertThrows(QueryException.class, () -> new Query("<a/>/(/ < 3)"));
    assertEquals(ErrorCode.ERR_PARSING_ERROR, error.getCode());
  }

  /** A path whose order is known is not sorted: the first node is returned before the error of a later one. */
  @ParameterizedTest
  @ValueSource(strings = { "fn:exists($x/b[?P])", "fn:exists($x/b/c[?P])", "fn:exists($x/b/c/d[?P])",
      "fn:exists($x/descendant::b[?P])", "fn:exists($x/b/descendant::c[?P])", "fn:exists($x/b/self::b[?P])",
      "fn:exists($x/b/@i[?P])", "fn:exists($x/b/@i/self::node()[?P])", "fn:exists($f/following-sibling::b[?P])",
      "fn:exists($f/following-sibling::b/c[?P])", "fn:exists($f/self::first/following-sibling::b[?P])",
      "fn:exists($f/following::b[?P])", "$f/fn:exists($$/self::first/following::b[?P])",
      "$f/fn:exists($$/../following::b[?P])", "$x/fn:exists($$/b[?P])", "$x/fn:exists($$/b/c[?P])",
      "$f/fn:exists($$/../b[?P])", "$f/fn:exists($$/../b/c[?P])", "$f/fn:exists($$/../../r/b[?P])",
      "$f/fn:exists($$/../following-sibling::b[?P])", "$x/fn:exists($$/descendant::b[?P])" })
  public void pathsFromOneNodeAreLazy(String path) {
    String query =
        "let $x := <top><r><first/><b i='1'><c><d/></c></b><b bad='1' i='bad'><c bad='1'><d bad='1'/></c></b></r><b/>"
            + "<b bad='1'/></top>/r let $f := $x/first return " + path.replace("P",
                                                                               "if ($$/@bad or fn:string($$) = 'bad') then fn:error() else fn:true()");
    assertEquals("true", serialize(query));
    assertThrows(QueryException.class, () -> serialize(query.replace("fn:exists", "fn:count")));
  }

  private static String serialize(String query) {
    StringWriter out = new StringWriter();
    new Query(query).serialize(new BrackitQueryContext(), new PrintWriter(out, true));
    return out.toString();
  }

  /** The parents of these attributes contain each other, so that the children of the parents must be sorted. */
  @Test
  public void parentsOfSeveralNodesAreNotSeparate() {
    forEachTree(model -> {
      for (int i = 0; i < model.nodes().size(); i++) {
        int context = i;
        List<Integer> parents = model.select(node -> model.has(Axis.ANCESTOR_OR_SELF, context, node) && !model.select(
                                                                                                                      a -> model.has(Axis.ATTRIBUTE,
                                                                                                                                     node,
                                                                                                                                     a))
                                                                                                              .isEmpty());
        assertEquals(model.select(node -> parents.stream().anyMatch(parent -> model.has(Axis.CHILD, parent, node))),
                     answer(model, "$x/ancestor-or-self::node()/@*/../node()", context));
      }
    });
  }

  @ParameterizedTest
  @ValueSource(strings = { "parent", "ancestor", "following", "preceding", "following-sibling", "preceding-sibling",
      "child", "descendant", "attribute" })
  public void anAttributeWithoutAnElementIsAlone(String axis) {
    assertEquals("0", serialize("count(attribute i {1}/" + axis + "::node())"));
  }
}
