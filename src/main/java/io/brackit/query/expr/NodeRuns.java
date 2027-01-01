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

import io.brackit.query.jdm.node.Node;

/**
 * Brings nodes into document order without duplicates while they are added. Nodes that are in order already are
 * compared
 * once with their predecessor and stay where they are. Each violation begins a new run, and runs are merged as soon as
 * they have a similar length. Equal nodes are dropped when they meet.
 */
final class NodeRuns {
  private final boolean findNested;

  private Node<?>[] nodes = new Node<?>[16];

  private int size;

  /** Where the runs begin; null as long as there is only one. */
  private int[] starts;

  private int runs = 1;

  private boolean separate;

  /**
   * @param findNested
   *                   whether {@link #isSeparate()} is asked for; this takes a second look at each pair of neighbours
   */
  NodeRuns(boolean findNested) {
    this.findNested = findNested;
    this.separate = findNested;
  }

  /**
   * @param isKnownToFollow
   *                        whether the node follows the one added before it by rule, and is not in it
   */
  void add(Node<?> node, boolean isKnownToFollow) {
    if (!isKnownToFollow && size > 0) {
      Node<?> last = nodes[size - 1];
      int order = last.cmp(node);
      if (order == 0) {
        return;
      }
      if (order > 0) {
        beginRun();
      } else if (separate && last.isAncestorOf(node)) {
        separate = false;
      }
    }
    if (size == nodes.length) {
      nodes = Arrays.copyOf(nodes, size + (size >> 1));
    }
    nodes[size++] = node;
  }

  /** The nodes in document order, each of them once. */
  PathStepExpr.ItemArray finish() {
    while (runs > 1) {
      mergeLastRuns();
    }
    return new PathStepExpr.ItemArray(nodes, size);
  }

  /** Whether it is known that no node contains another one. */
  boolean isSeparate() {
    return separate;
  }

  private void beginRun() {
    separate = false;
    if (starts == null) {
      starts = new int[8];
    }
    // each run is more than twice as long as the next one, so that a node is merged only log(n) times
    while (runs > 1 && starts[runs - 1] - starts[runs - 2] <= 2 * (size - starts[runs - 1])) {
      mergeLastRuns();
    }
    if (runs == starts.length) {
      starts = Arrays.copyOf(starts, runs * 2);
    }
    starts[runs++] = size;
  }

  private void mergeLastRuns() {
    int to = starts[runs - 2];
    int right = starts[runs - 1];
    Node<?>[] left = Arrays.copyOfRange(nodes, to, right);
    int i = 0;
    while (i < left.length && right < size) {
      int order = left[i].cmp(nodes[right]);
      if (order > 0) {
        nodes[to++] = nodes[right++];
      } else {
        nodes[to++] = left[i++];
        if (order == 0) {
          right++;
        }
      }
    }
    System.arraycopy(left, i, nodes, to, left.length - i);
    to += left.length - i;
    System.arraycopy(nodes, right, nodes, to, size - right);
    size = to + size - right;
    runs--;
  }
}
