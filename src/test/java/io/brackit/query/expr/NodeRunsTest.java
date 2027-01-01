package io.brackit.query.expr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.jdm.node.Node;

/** spec/PATH-document-order.md, PATH-102 and PATH-103. */
public class NodeRunsTest {
  private final CountingNodes store = new CountingNodes();

  /** The children of one element. */
  private List<Node<?>> nodes(int size) {
    Node<?> root = (Node<?>) new Query("<r>{for $n in 1 to " + size + " return <a/>}</r>").evaluate(
                                                                                                    new BrackitQueryContext());
    List<Node<?>> nodes = new ArrayList<>();
    for (Node<?> a = root.getFirstChild(); a != null; a = a.getNextSibling()) {
      nodes.add(store.wrap(a));
    }
    return nodes;
  }

  private static List<Integer> order(List<Node<?>> nodes, List<Integer> added) {
    NodeRuns runs = new NodeRuns(false);
    for (int index : added) {
      runs.add(nodes.get(index), false);
    }
    PathStepExpr.ItemArray result = runs.finish();
    List<Integer> order = new ArrayList<>();
    for (int i = 0; i < result.size(); i++) {
      order.add(nodes.indexOf(result.items()[i]));
    }
    return order;
  }

  @Test
  public void anyOrderBecomesDocumentOrderWithoutDuplicates() {
    Random random = new Random(1);
    List<Node<?>> nodes = nodes(60);
    for (int i = 0; i < 2_000; i++) {
      List<Integer> added = new ArrayList<>();
      while (random.nextInt(8) != 0) {
        int start = random.nextInt(nodes.size());
        for (int j = start; j < Math.min(nodes.size(), start + random.nextInt(20)); j += 1 + random.nextInt(3)) {
          added.add(j);
        }
      }
      assertEquals(new ArrayList<>(new TreeSet<>(added)), order(nodes, added), added.toString());
    }
  }

  /** The exact work for the given order of 64 nodes: u up, d down, t twice, r the two halves the wrong way round. */
  @ParameterizedTest
  @CsvSource({ "u, 63", "t, 127", "r, 95", "d, 213", "b, 64" })
  public void work(String kind, int expected) {
    List<Node<?>> nodes = nodes(64);
    List<Integer> added = new ArrayList<>();
    for (int i = 0; i < 64; i++) {
      switch (kind) {
        case "u" -> added.add(i);
        case "t" -> {
          added.add(i);
          added.add(i);
        }
        case "r" -> added.add((i + 32) % 64);
        case "d" -> added.add(63 - i);
        default -> added.add(i == 63 ? 0 : i + 1);
      }
    }
    store.comparisons = 0;
    List<Integer> order = order(nodes, added);
    assertEquals(64, order.size());
    assertEquals(expected, store.comparisons);
  }

  /** PATH-103 for random input: the check of the neighbours and a merge of depth log(r). */
  @Test
  public void workOfMergingIsLimited() {
    Random random = new Random(2);
    List<Node<?>> nodes = nodes(1_000);
    for (int i = 0; i < 40; i++) {
      List<Integer> added = new ArrayList<>();
      int count = 1 + random.nextInt(1_000);
      int length = 1 + random.nextInt(30);
      int runs = 1;
      int last = -1;
      for (int j = 0; j < count; j++) {
        int next = j % length == 0 ? random.nextInt(1_000) : Math.min(999, last + 1);
        runs += next < last ? 1 : 0;
        added.add(next);
        last = next;
      }
      store.comparisons = 0;
      order(nodes, added);
      double limit = count * (Math.log(runs) / Math.log(2) + 2);
      assertTrue(store.comparisons <= limit, store.comparisons + " of " + limit + " for " + runs + " runs");
    }
  }

  /** A node that is known to follow is not compared. */
  @Test
  public void knownNeighboursAreNotCompared() {
    List<Node<?>> nodes = nodes(3);
    NodeRuns runs = new NodeRuns(true);
    runs.add(nodes.get(0), false);
    runs.add(nodes.get(1), true);
    runs.add(nodes.get(2), true);
    assertEquals(0, store.comparisons);
    assertEquals(3, runs.finish().size());
    assertSame(nodes.get(2), runs.finish().items()[2]);
  }

  @Test
  public void nestedNeighboursAreFound() {
    Node<?> root = store.wrap((Node<?>) new Query("<r><a><b/></a><c/></r>").evaluate(new BrackitQueryContext()));
    Node<?> a = root.getFirstChild();
    Node<?> b = a.getFirstChild();
    Node<?> c = a.getNextSibling();
    assertTrue(isSeparate(true, a, c));
    assertTrue(isSeparate(true, b, c));
    assertTrue(isSeparate(true, a, a, c));
    assertTrue(!isSeparate(true, a, b, c));
    assertTrue(!isSeparate(true, a, c, root));
    assertTrue(!isSeparate(false, a, c));
  }

  private static boolean isSeparate(boolean findNested, Node<?>... nodes) {
    NodeRuns runs = new NodeRuns(findNested);
    for (Node<?> node : nodes) {
      runs.add(node, false);
    }
    runs.finish();
    return runs.isSeparate();
  }
}
