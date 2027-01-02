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
package io.brackit.query.expr;

import java.util.Arrays;

import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.IntNumeric;
import io.brackit.query.util.ExprUtil;
import io.brackit.query.ErrorCode;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.Tuple;
import io.brackit.query.sequence.BaseIter;
import io.brackit.query.sequence.LazySequence;
import io.brackit.query.sequence.TypedSequence;
import io.brackit.query.jdm.Axis;
import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.node.Node;

/**
 * <p>
 * This class implements a path step of the form E1/E2 with the enforcement of
 * de-duplication and sorting according to the XQuery/XPath semantics:
 * </p>
 *
 * <pre>
 * E1/E2
 * =>
 * fs:ddo(
 * for $fs:dot in E1
 * return E2
 * )
 * </pre>
 *
 * </p>
 * <p>
 * Longer paths of the form E1/E2/../EN are realized through multiple path step
 * expressions with a left-precedence:
 * </p>
 * <p>
 *
 * <pre>
 * E1/E2/../EN = ((E1/E2)/..)/EN
 * </pre>
 *
 * </p>
 * <p>
 * Most steps return their nodes in this order without duplicates, and sorting them would be wasted work. The rules are
 * those of <code>spec/PATH-document-order.md</code>. The optimizer marks the steps for which they hold in any case
 * (<code>skipDDO</code>). For the others, this class knows from the sequence that goes into the step what is known of
 * its nodes, and looks at neighbours only where the rules leave something open.
 * </p>
 *
 * @author Sebastian Baechle
 */
public class PathStepExpr implements Expr {
  /** What must hold for input nodes in document order, so that the results in their order are in document order too. */
  private enum Needs {
    /** Nothing else: each input node stands for itself or for its attributes. */
    NOTHING,
    /** No input node is in the subtree of another one. */
    SEPARATE_SUBTREES,
    /** No input node is in the subtree of the parent of another one. */
    SEPARATE_PARENTS,
    /** There is no such condition but a single input node. */
    ONE_NODE,
    /** The step is no axis step, and nothing is known of its results. */
    UNKNOWN
  }

  final Expr e2;
  final Expr e1;
  final boolean bindItem;
  final boolean bindPos;
  final boolean bindSize;
  final int bindCount;
  final boolean lastStep;
  final boolean skipDDO;
  final boolean checkInput;
  private final boolean isKept;
  private final Needs needs;
  /** Whether the input nodes tell in which order their results are, so that they are not all needed at once. */
  private final boolean isLocal;
  /** Whether no result for one input node contains another one. */
  private final boolean isFlat;
  /** Whether the results for a node inside of the subtree in question are among those for the node before. */
  private final boolean isCovering;
  private final boolean isAttributeStep;

  public PathStepExpr(Expr e1, Expr e2, boolean bindItem, boolean bindPos, boolean bindSize, boolean lastStep,
      boolean skipDDO, boolean checkInput) {
    this(e1, e2, bindItem, bindPos, bindSize, lastStep, skipDDO, checkInput, null, true, false);
  }

  /**
   * @param skipDDO
   *                   the result is in document order without duplicates as it is
   * @param checkInput
   *                   it is if the input is at most one node
   * @param axis
   *                   the axis if the step is an axis step, or null
   * @param isFiltered
   *                   whether the axis step has predicates
   * @param isKept
   *                   whether the result is kept for a second use while it is returned the first time
   */
  public PathStepExpr(Expr e1, Expr e2, boolean bindItem, boolean bindPos, boolean bindSize, boolean lastStep,
      boolean skipDDO, boolean checkInput, Axis axis, boolean isFiltered, boolean isKept) {
    this.e1 = e1;
    this.e2 = e2;
    this.bindItem = bindItem;
    this.bindPos = bindPos;
    this.bindSize = bindSize;
    this.lastStep = lastStep;
    this.skipDDO = skipDDO;
    this.checkInput = checkInput;
    this.isKept = isKept && lastStep || axis == Axis.ANCESTOR || axis == Axis.ANCESTOR_OR_SELF || axis == Axis.PRECEDING
        || axis == Axis.PRECEDING_SIBLING;
    this.needs = needs(axis);
    this.isLocal = needs != Needs.ONE_NODE && needs != Needs.UNKNOWN;
    this.isFlat = axis == Axis.CHILD || axis == Axis.ATTRIBUTE || axis == Axis.SELF || axis == Axis.PARENT || axis
        == Axis.FOLLOWING_SIBLING || axis == Axis.PRECEDING_SIBLING;
    this.isCovering = !isFiltered && axis != Axis.CHILD;
    this.isAttributeStep = axis == Axis.ATTRIBUTE;
    bindCount = (bindItem ? 1 : 0) + (bindPos ? 1 : 0) + (bindSize ? 1 : 0);
  }

  private static Needs needs(Axis axis) {
    return switch (axis) {
      case SELF, ATTRIBUTE -> Needs.NOTHING;
      case CHILD, DESCENDANT, DESCENDANT_OR_SELF -> Needs.SEPARATE_SUBTREES;
      case FOLLOWING_SIBLING -> Needs.SEPARATE_PARENTS;
      case PARENT, ANCESTOR, ANCESTOR_OR_SELF, FOLLOWING, PRECEDING, PRECEDING_SIBLING -> Needs.ONE_NODE;
      case null, default -> Needs.UNKNOWN;
    };
  }

  @Override
  public Sequence evaluate(QueryContext ctx, Tuple t) {
    Sequence in = e1.evaluate(ctx, t);
    if (in instanceof PathSequence nodes && isLocal) {
      return afterPath(ctx, t, nodes);
    }
    if (in instanceof Item && (skipDDO || checkInput || needs != Needs.UNKNOWN)) {
      return afterItem(ctx, t, in);
    }
    return in == null ? null : afterSequence(ctx, t, in);
  }

  private Sequence afterItem(QueryContext ctx, Tuple t, Sequence in) {
    Steps steps = isFlat ? new SeparateSteps(ctx, t, in, false) : new Steps(ctx, t, in, false);
    return isKept ? new KeptSteps(steps) : steps;
  }

  private Sequence afterSequence(QueryContext ctx, Tuple t, Sequence in) {
    if (checkInput) {
      if (isLocal && in instanceof TypedSequence typed && typed.unconstrained() instanceof PathSequence nodes) {
        return afterPath(ctx, t, nodes); // the value of a variable
      }
      in = ExprUtil.materialize(in);
      if (in == null) {
        return null;
      }
      if (in instanceof Item) {
        return afterItem(ctx, t, in);
      }
    }
    Steps steps = new Steps(ctx, t, in, false);
    return skipDDO ? steps : new SortedSteps(steps);
  }

  private Sequence afterPath(QueryContext ctx, Tuple t, PathSequence in) {
    boolean separate = in.isSeparate();
    // If the path starts with the result of another path, this was read once only, and its own result was kept.
    boolean isContinued = checkInput || in.isContinued();
    Steps steps;
    // what is known from the rules, or from the path before
    if (skipDDO || needs == Needs.NOTHING || needs == Needs.SEPARATE_SUBTREES && separate) {
      steps = isFlat && (separate || isAttributeStep)
          ? new SeparateSteps(ctx, t, in, isContinued)
          : new Steps(ctx, t, in, isContinued);
    } else {
      steps = new CheckedSteps(ctx, t, in, isContinued);
    }
    return isKept || isContinued && lastStep ? new KeptSteps(steps) : steps;
  }

  /** Nodes in document order without duplicates, or items that are no nodes. */
  private abstract static class PathSequence extends LazySequence {
    /** Whether it is known that no node contains another one. */
    boolean isSeparate() {
      return false;
    }

    /** Whether the path starts with the result of another path that is not kept. */
    boolean isContinued() {
      return false;
    }

    @Override
    public abstract PathIter iterate();
  }

  private abstract static class PathIter extends BaseIter {
    /** Whether the node that was returned last can be in one that was returned before. */
    boolean isNested;

    /** The results for the input node in question. */
    Iter out;
  }

  /** The results for each input node, one after the other. */
  private class Steps extends PathSequence {
    final QueryContext ctx;
    final Sequence in;
    final Tuple t;
    final boolean isContinued;

    Steps(QueryContext ctx, Tuple t, Sequence in, boolean isContinued) {
      this.ctx = ctx;
      this.t = t;
      this.in = in;
      this.isContinued = isContinued;
    }

    @Override
    final boolean isContinued() {
      return isContinued;
    }

    @Override
    public PathIter iterate() {
      PathIter steps = in instanceof Item item
          ? new ItemContextPathStepIter(ctx, t, item)
          : new SequenceContextPathStepIter(ctx, t, bindSize ? in.size() : null, in.iterate());
      steps.isNested = !isSeparate();
      return steps;
    }

    public String toString() {
      return e1 + "/" + e2;
    }
  }

  private final class SeparateSteps extends Steps {
    SeparateSteps(QueryContext ctx, Tuple t, Sequence in, boolean isContinued) {
      super(ctx, t, in, isContinued);
    }

    @Override
    boolean isSeparate() {
      return true;
    }
  }

  private final class CheckedSteps extends Steps {
    CheckedSteps(QueryContext ctx, Tuple t, Sequence in, boolean isContinued) {
      super(ctx, t, in, isContinued);
    }

    @Override
    public PathIter iterate() {
      return new CheckedIter(ctx, t, ((PathSequence) in).iterate());
    }
  }

  private Sequence performStep(QueryContext ctx, Tuple tuple, Item item, IntNumeric pos, IntNumeric size) {
    if (!(item instanceof Node<?>)) {
      throw nonNode(item);
    }
    if (bindCount == 0) {
      return e2.evaluate(ctx, tuple);
    }
    Sequence[] focus = new Sequence[bindCount];
    int p = 0;
    if (bindItem) {
      focus[p++] = item;
    }
    if (bindPos) {
      focus[p++] = pos;
    }
    if (bindSize) {
      focus[p] = size;
    }
    return e2.evaluate(ctx, tuple.concat(focus));
  }

  private static QueryException nonNode(Item item) {
    return new QueryException(ErrorCode.ERR_PATH_STEP_RETURNED_NON_NODE_VALUE,
                              "Intermediate step in path expression returned a non-node: %s",
                              item.itemType());
  }

  private static QueryException mixedResult() {
    return new QueryException(ErrorCode.ERR_PATH_STEP_RETURNED_NODE_AND_NON_NODE_VALUES,
                              "Path step returned both nodes and non-node values");
  }

  private class ItemContextPathStepIter extends PathIter {
    final QueryContext ctx;
    final Tuple t;
    final Item item;
    Boolean nodeOnly;

    ItemContextPathStepIter(QueryContext ctx, Tuple t, Item item) {
      this.ctx = ctx;
      this.t = t;
      this.item = item;
    }

    @Override
    public Item next() {
      if (out == null) {
        if (nodeOnly != null) {
          // step was already performed
          return null;
        }
        Sequence s = performStep(ctx, t, item, Int32.ONE, Int32.ONE);
        if (s == null) {
          // just set it to some value
          // to avoid multiple evaluation of
          // next step
          nodeOnly = Boolean.TRUE;
          return null;
        }
        out = s.iterate();
      }

      Item next = out.next();
      if (next != null) {
        // check if step returns mixed output
        if (nodeOnly == null) {
          nodeOnly = (next instanceof Node);
        } else if ((lastStep) && ((nodeOnly) ^ (next instanceof Node))) {
          throw mixedResult();
        }
      }
      return next;
    }

    @Override
    public void close() {
      if (out != null) {
        out.close();
      }
    }

  }

  private class SequenceContextPathStepIter extends PathIter {
    final QueryContext ctx;
    final Tuple tuple;
    final IntNumeric inSeqSize;
    final Iter in;
    Boolean nodeOnly;
    IntNumeric pos = Int32.ZERO;

    SequenceContextPathStepIter(QueryContext ctx, Tuple tuple, IntNumeric inSeqSize, Iter in) {
      this.ctx = ctx;
      this.tuple = tuple;
      this.inSeqSize = inSeqSize;
      this.in = in;
    }

    @Override
    public Item next() {
      while (true) {
        if (out != null) {
          Item next = out.next();
          if (next != null) {
            // check if step returns mixed output
            if (nodeOnly == null) {
              nodeOnly = (next instanceof Node);
            } else if ((lastStep) && ((nodeOnly) ^ (next instanceof Node))) {
              throw mixedResult();
            }
            return next;
          }
          out.close();
          out = null;
        }

        // The same as performStep(), written out: this loop runs for each node of most paths, and the call makes it
        // measurably slower.
        Tuple current = tuple;
        Item item = in.next();

        if (item == null) {
          return null;
        }
        if (!(item instanceof Node<?>)) {
          throw nonNode(item);
        }

        if (bindCount > 0) {
          Sequence[] tmp = new Sequence[bindCount];
          int p = 0;
          if (bindItem) {
            tmp[p++] = item;
          }
          if (bindPos) {
            tmp[p++] = (pos = pos.inc());
          }
          if (bindSize) {
            tmp[p] = inSeqSize;
          }
          current = current.concat(tmp);
        }

        Sequence s = e2.evaluate(ctx, current);
        out = (s != null) ? s.iterate() : null;
      }
    }

    @Override
    public void close() {
      in.close();
      if (out != null) {
        out.close();
      }
    }

  }

  /**
   * The results for input nodes in document order that may contain each other. If an input node has results, they can
   * be returned as they are if the next input node is outside of a subtree. Only the results for input nodes that share
   * such a subtree are collected.
   */
  private final class CheckedIter extends PathIter {
    final QueryContext ctx;
    final Tuple tuple;
    final PathIter in;
    /** The input node after the ones whose results are returned. */
    Item ahead;
    boolean isAtEnd;

    CheckedIter(QueryContext ctx, Tuple tuple, PathIter in) {
      this.ctx = ctx;
      this.tuple = tuple;
      this.in = in;
    }

    @Override
    public Item next() {
      while (true) {
        if (out != null) {
          Item next = out.next();
          if (next != null) {
            return next;
          }
          out.close();
          out = null;
        }
        Item item = ahead != null ? ahead : nextInput();
        if (item == null) {
          return null;
        }
        ahead = null;
        out = perform(item);
        if (out == null) {
          continue;
        }
        Item first = out.next();
        if (first == null) {
          out.close();
          out = null;
        } else {
          isNested = !isFlat;
          Node<?> node = (Node<?>) item;
          Node<?> subtree = needs == Needs.SEPARATE_PARENTS ? node.getParent() : node;
          if (!findInside(subtree)) {
            return first;
          }
          out = collect(first, subtree);
          isNested = true;
        }
      }
    }

    /** An iterator is not asked again after its last item. */
    private Item nextInput() {
      Item item = isAtEnd ? null : in.next();
      isAtEnd = item == null;
      return item;
    }

    private Iter perform(Item item) {
      // An axis step does not use the position or the number of its input nodes.
      Sequence s = performStep(ctx, tuple, item, null, null);
      return s != null ? s.iterate() : null;
    }

    /** Reads up to the next input node whose results are not known yet. Whether it is in the subtree. */
    private boolean findInside(Node<?> subtree) {
      while ((ahead = nextInput()) != null) {
        if (!(ahead instanceof Node<?> node) || !isInside(node, subtree)) {
          return false;
        }
        if (!isCovered(node, subtree)) {
          return true;
        }
      }
      return false;
    }

    /** Whether all results for the node are among those for the node before; an attribute is no descendant. */
    private boolean isCovered(Node<?> node, Node<?> subtree) {
      return isCovering && (needs == Needs.SEPARATE_PARENTS
          ? node.isChildOf(subtree)
          : node.getKind() != Kind.ATTRIBUTE);
    }

    private boolean isInside(Node<?> node, Node<?> subtree) {
      return (in.isNested || needs == Needs.SEPARATE_PARENTS) && subtree.isAncestorOf(node);
    }

    private Iter collect(Item first, Node<?> subtree) {
      NodeRuns runs = new NodeRuns(false);
      for (Item node = first; node != null; node = out.next()) {
        runs.add((Node<?>) node, true);
      }
      out.close();
      do {
        out = perform(ahead);
        if (out != null) {
          boolean isKnown = false;
          for (Item node; (node = out.next()) != null; isKnown = true) {
            runs.add((Node<?>) node, isKnown);
          }
          out.close();
        }
      } while (findInside(subtree));
      return new ItemArrayIter(runs.finish(), true);
    }

    @Override
    public void close() {
      in.close();
      if (out != null) {
        out.close();
      }
    }
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) {
    return ExprUtil.asItem(evaluate(ctx, tuple));
  }

  /** The first items of an array. */
  static final class ItemArray {
    private final Item[] items;
    private final int size;

    ItemArray(Item[] items, int size) {
      this.items = items;
      this.size = size;
    }

    Item[] items() {
      return items;
    }

    int size() {
      return size;
    }
  }

  private static final class ItemArrayIter extends PathIter {
    final Item[] items;
    final int size;
    int next;

    ItemArrayIter(ItemArray array, boolean isNested) {
      this.items = array.items();
      this.size = array.size();
      this.isNested = isNested;
    }

    @Override
    public Item next() {
      return next < size ? items[next++] : null;
    }

    @Override
    public void close() {
    }
  }

  /** The results as they come; after the last one they are kept, so that the path is not evaluated again. */
  private final class KeptSteps extends PathSequence {
    final Steps steps;
    volatile ItemArray results; // computed on demand

    KeptSteps(Steps steps) {
      this.steps = steps;
    }

    @Override
    boolean isSeparate() {
      return steps.isSeparate();
    }

    @Override
    public PathIter iterate() {
      ItemArray kept = results; // volatile read
      if (kept != null) {
        return new ItemArrayIter(kept, !isSeparate());
      }
      PathIter it = steps.iterate();
      return new PathIter() {
        Item[] read = new Item[8];
        int size;
        boolean isAtEnd;

        @Override
        public Item next() {
          Item next = isAtEnd ? null : it.next();
          isNested = it.isNested;
          if (next == null) {
            isAtEnd = true;
            results = new ItemArray(read, size);
            return null;
          }
          if (size == read.length) {
            read = Arrays.copyOf(read, 2 * size);
          }
          read[size++] = next;
          return next;
        }

        @Override
        public void close() {
          it.close();
        }
      };
    }
  }

  /** The results in document order without duplicates if they are nodes. */
  private final class SortedSteps extends PathSequence {
    final Steps steps;
    // volatile fields because they are
    // computed on demand
    volatile ItemArray nodes;
    volatile boolean atomicOnly;
    boolean isSeparate;

    SortedSteps(Steps steps) {
      this.steps = steps;
    }

    @Override
    boolean isSeparate() {
      return isAttributeStep || nodes != null && isSeparate; // volatile read first
    }

    @Override
    public PathIter iterate() {
      return new PathIter() {
        PathIter it;

        @Override
        public Item next() {
          if (it == null) {
            if (nodes == null && !atomicOnly) { // volatile reads
              it = steps.iterate();
              Item next = it.next();
              if (!(next instanceof Node<?> node)) {
                // pretend it was atomic if there is no item
                atomicOnly = true;
                return next;
              }
              sort(node);
            }
            it = atomicOnly ? steps.iterate() : new ItemArrayIter(nodes, !SortedSteps.this.isSeparate());
            isNested = it.isNested;
          }
          return it.next();
        }

        private void sort(Node<?> first) {
          boolean isKnown = needs != Needs.UNKNOWN;
          NodeRuns runs = new NodeRuns(!lastStep && !isAttributeStep && (isFlat || !isKnown));
          try {
            Iter results = null;
            for (Item node = first; node != null; node = it.next()) {
              if (!(node instanceof Node<?> result)) {
                throw mixedResult();
              }
              runs.add(result, isKnown && it.out == results);
              results = it.out;
            }
          } finally {
            it.close();
            it = null;
          }
          ItemArray sorted = runs.finish();
          isSeparate = runs.isSeparate();
          nodes = sorted;
        }

        @Override
        public void close() {
          if (it != null) {
            it.close();
          }
        }
      };
    }
  }

  @Override
  public boolean isUpdating() {
    return ((e1.isUpdating()) || (e2.isUpdating()));
  }

  @Override
  public boolean isVacuous() {
    return false;
  }

  public String toString() {
    return e1 + "/" + e2;
  }
}
