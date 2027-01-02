package io.brackit.query.expr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.node.Node;
import io.brackit.query.sequence.ItemSequence;

/**
 * spec/PATH-document-order.md: how often a path compares two nodes. The document has n elements a; each of them has an
 * attribute i, a child b with a child c with a child d, and
 * the children e and f.
 */
public class PathWorkTest {
  private static final String DECLARATIONS = "declare variable $r external; declare variable $x external; "
      + "declare variable $y external; declare variable $z external; ";

  private final CountingNodes store = new CountingNodes();

  private final BrackitQueryContext context = new BrackitQueryContext();

  private void bind(int size) {
    Node<?> root = (Node<?>) new Query("<r>{for $n in 1 to " + size
        + " return <a i='1'><b><c><d/></c></b><e/><f/></a>}</r>").evaluate(new BrackitQueryContext());
    List<Node<?>> elements = new ArrayList<>();
    List<Node<?>> children = new ArrayList<>();
    for (Node<?> a = root.getFirstChild(); a != null; a = a.getNextSibling()) {
      elements.add(store.wrap(a));
      children.add(store.wrap(a.getFirstChild()));
    }
    context.bind(new QNm("r"), store.wrap(root));
    context.bind(new QNm("x"), sequence(elements));
    context.bind(new QNm("y"), sequence(children));
    context.bind(new QNm("z"), sequence(children.reversed()));
  }

  private static Sequence sequence(List<Node<?>> nodes) {
    return nodes.size() == 1 ? nodes.get(0) : new ItemSequence(nodes.toArray(new Item[0]));
  }

  private int length(Sequence sequence) {
    int length = 0;
    if (sequence != null) {
      try (Iter items = sequence.iterate()) {
        while (items.next() != null) {
          length++;
        }
      }
    }
    return length;
  }

  private Sequence execute(String path) {
    return new Query(DECLARATIONS + path).execute(context);
  }

  private long comparisons(String path, int results) {
    store.comparisons = 0;
    assertEquals(results, length(execute(path)), path);
    return store.comparisons;
  }

  /** A rule decides these paths: nothing is compared. */
  @ParameterizedTest
  @ValueSource(strings = { "$r/a/b", "$r/a/b/c/d", "$r/a/descendant::d", "$r/a/descendant-or-self::a", "$r/a/@i",
      "$r/a/self::a", "$r/a/b/self::b/c", "$r//b", "$r//a/@i", "$r//a/self::a", "$r//a/@i/self::node()",
      "let $p := $r/a return $p/b", "let $p := $r/a return $p/b/c/d",
      "let $p := $r/a let $q := $p/b return ($q, $q/c)[?self::c]", "let $p := $r//b return $p/self::b",
      "(let $p := $r/a return ($p, $p/b))[?self::b]", "(let $p := $r/a/b return ($p/c, $p/c/d))[?self::d]",
      "(let $p := $r/a[?b] return ($p, $p/descendant::d))[?self::d]" })
  public void knownPathsCompareNothing(String path) {
    for (int size : new int[] { 1, 10, 1_500 }) {
      bind(size);
      assertEquals(0, comparisons(path, size), size + " nodes: " + path);
    }
  }

  /** One comparison for each pair of neighbours is enough where no rule decides. Before, there were two. */
  @ParameterizedTest
  @CsvSource({ "$x/b, 1", "$x/descendant::d, 1", "$x/@i, 1", "$y/.., 1", "$y/following-sibling::e, 1", "$x/b/c, 2",
      "$x/b/c/d, 2", "$x/b/descendant::d, 2", "$x/@i/self::node(), 1", "$r/a/b/.., 1", "$r/a/b/../b/c, 2",
      "$r/a/b/following-sibling::e, 1", "$r//b/c, 1", "$r//b/c/d, 1", "$r//b/descendant::d, 1",
      "$r//c/../following-sibling::e, 3", "$y/ancestor::a, 1" })
  public void neighboursAreComparedOnce(String path, int perNode) {
    for (int size : new int[] { 1, 10, 1_500 }) {
      bind(size);
      long limit = (long) perNode * (size - 1);
      assertTrue(comparisons(path, size) <= limit, size + " nodes: " + path + ": " + store.comparisons);
    }
  }

  @Test
  public void aHundredThousandNodesAreComparedOnce() {
    bind(100_000);
    for (String path : new String[] { "$r/a/b", "$r/a/descendant::d", "$r/a/@i" }) {
      assertEquals(0, comparisons(path, 100_000), path);
    }
    for (String path : new String[] { "$x/b", "$x/descendant::d", "$x/@i", "$y/..", "$y/following-sibling::e",
        "$r/a/b/..", "$r/a/b/following-sibling::e" }) {
      assertEquals(99_999, comparisons(path, 100_000), path);
    }
  }

  /** Input nodes without results need no comparison. */
  @Test
  public void stepsWithoutResultsCompareNothing() {
    bind(100);
    assertEquals(0, comparisons("$x/none", 0));
    assertEquals(0, comparisons("$r//b/none", 0));
    assertEquals(0, comparisons("$r/a/f/following-sibling::node()", 0));
  }

  /** The following siblings of all nodes but the first one are found already. */
  @Test
  public void siblingsAreNotSearchedAgain() {
    bind(1_500);
    assertTrue(comparisons("$r/a/following-sibling::a", 1_499) <= 1_500, "comparisons: " + store.comparisons);
    store.calls = 0;
    length(execute("$r/a/following-sibling::a"));
    assertTrue(store.calls <= 20 * 1_500, "calls: " + store.calls);
  }

  /** The descendants of a node inside of another one are found already. */
  @Test
  public void nestedSubtreesAreNotSearchedAgain() {
    Node<?> leaf = (Node<?>) new Query("<a/>").evaluate(new BrackitQueryContext());
    for (int i = 0; i < 300; i++) {
      Node<?> parent = (Node<?>) new Query("<a/>").evaluate(new BrackitQueryContext());
      parent.append(leaf);
      leaf = parent;
    }
    context.bind(new QNm("r"), store.wrap(leaf));
    context.bind(new QNm("x"), store.wrap(leaf));
    context.bind(new QNm("y"), store.wrap(leaf));
    context.bind(new QNm("z"), store.wrap(leaf));
    assertEquals(299, comparisons("$r//a/descendant::a", 299));
    assertEquals(299, comparisons("$r//a/descendant-or-self::a", 300));
    store.calls = 0;
    length(execute("$r//a/descendant::a"));
    assertTrue(store.calls <= 20 * 300, "calls: " + store.calls);
  }

  /** A sequence in the wrong order is the worst case; it is merged, not compared with each other node. */
  @Test
  public void reversedNodesAreMerged() {
    bind(1_024);
    assertTrue(comparisons("$z/c", 1_024) <= 1_024 * 11, "comparisons: " + store.comparisons);
  }

  /** What was sorted once and kept before is not searched again. */
  @ParameterizedTest
  @ValueSource(strings = { "$r//b/c", "$r//a/@i", "$r//b/c/d", "$x/b", "$y/..", "$r/a[?last()]/preceding-sibling::a",
      "$r/a[?last()]/b/c/ancestor::*", "$r/a[?last()]/preceding::a", "$r/a[?last()]/b/ancestor-or-self::*",
      "$r/fn:trace($$//a/@i, 'x')" })
  public void theSecondUseOfAResultIsFree(String path) {
    bind(20);
    Sequence result = execute(path);
    int length = length(result);
    assertTrue(length > 1, path);
    store.calls = 0;
    assertEquals(length, length(result));
    assertEquals(0, store.calls, path);
  }

  /** The same for the value of a variable. */
  @ParameterizedTest
  @ValueSource(strings = { "let $p := $r/a let $q := $p/b/c", "let $p := $r/a let $q := $p/b",
      "let $p := $r/a let $q := $p/b/c/d", "let $p := $r/a[?last()]/b let $q := $p/ancestor::*" })
  public void theSecondUseOfAVariableIsFree(String variables) {
    bind(20);
    store.calls = 0;
    execute(variables + " return fn:count($q)").iterate().next();
    long once = store.calls;
    store.calls = 0;
    execute(variables + " return fn:count($q) + fn:count($q)").iterate().next();
    assertEquals(once, store.calls);
    assertTrue(once > 1);
  }

  /** A path that was not sorted before is not kept, so that it takes no memory for its nodes. */
  @ParameterizedTest
  @ValueSource(strings = { "$r/a", "$r/a/b", "$y/../b", "$r/a/b/following-sibling::e" })
  public void plainPathsAreNotKept(String path) {
    bind(20);
    Sequence result = execute(path);
    length(result);
    store.calls = 0;
    length(result);
    assertTrue(store.calls >= 20, path);
  }

  /** The results for one input node are known to be in order, also if the path must be sorted. */
  @Test
  public void resultsForOneNodeAreNotCompared() {
    bind(100);
    assertEquals(99, comparisons("$r/a/f/preceding-sibling::*", 200));
  }

  /** The streams of the store are closed, also if only the first results are read. */
  @ParameterizedTest
  @ValueSource(strings = { "$r/a", "$r/a/b", "$r//b/c", "$r//b/none", "$r//a/@i", "$r/a/b/following-sibling::*",
      "$r/a/following-sibling::a", "$r//node()/descendant::node()[?1]", "$r//node()/descendant::node()[?fn:true()]",
      "$x/b", "$y/..", "$r/a/f/preceding-sibling::*", "let $p := $r/a return $p/b/c",
      "$r/descendant-or-self::node()/node()", "$r//a/fn:trace($$, 'x')" })
  public void streamsAreClosed(String path) {
    for (int length = 0; length <= 12; length++) {
      bind(3);
      store.openStreams = 0;
      try (Iter items = execute(path).iterate()) {
        for (int i = 0; i < length && items.next() != null; i++) {
          // read on
        }
      }
      assertEquals(0, store.openStreams, path + " after " + length);
    }
  }

  /** The first result is returned after a look at the next input node only. */
  @ParameterizedTest
  @ValueSource(strings = { "$r//b/c", "$r//a/@i", "$r/a/b/following-sibling::e", "$r//a/descendant::d", "$r//b/c/d",
      "let $p := $r/a return $p/b" })
  public void theFirstResultComesAtOnce(String path) {
    bind(1_500);
    store.calls = 0;
    try (Iter items = execute(path).iterate()) {
      items.next();
    }
    assertTrue(store.calls < 150, path + ": " + store.calls);
  }
}
