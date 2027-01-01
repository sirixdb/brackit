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
package io.brackit.query.node.d2linked;

import io.brackit.query.atomic.Atomic;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Una;
import io.brackit.query.node.parser.NodeSubtreeParser;
import io.brackit.query.update.UpdateList;
import io.brackit.query.node.stream.EmptyStream;
import io.brackit.query.jdm.DocumentException;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Stream;
import io.brackit.query.jdm.node.Node;

/**
 * Abstract base for all constructed nodes that may have children.
 *
 * @author Sebastian Baechle
 */
abstract class ParentD2Node extends D2Node {
  protected D2Node firstChild;

  /** The number of this node among the roots. */
  int fragmentID;

  protected static class SiblingStream implements Stream<D2Node> {
    D2Node node;

    SiblingStream(D2Node first) {
      node = first;
    }

    @Override
    public void close() {
      node = null;
    }

    @Override
    public D2Node next() throws DocumentException {
      if (node == null) {
        return null;
      }
      D2Node deliver = node;
      node = node.sibling;
      return deliver;
    }
  }

  private static final class FragmentScanner implements Stream<D2Node> {
    D2Node current;

    D2Node first;

    D2Node root;

    boolean inAttribute;

    public FragmentScanner(D2Node root) {
      this.root = root;
      current = root;
      first = root;
    }

    @Override
    public void close() {
      current = null;
    }

    @Override
    public D2Node next() throws DocumentException {
      if (current == null) {
        return null;
      }
      if (first != null) {
        D2Node deliver = first;
        first = null;
        return deliver;
      }
      D2Node next;
      if (current instanceof ElementD2Node && (next = ((ElementD2Node) current).firstAttribute) != null) {
        // try to descend to attribute
        inAttribute = true;
        current = next;
        return next;
      }

      if (current instanceof ParentD2Node && (next = ((ParentD2Node) current).firstChild) != null) {
        // try to descend to subtree
        current = next;
        return next;
      }

      while (current != root) {
        if ((next = current.sibling) != null) {
          // try to switch to sibling of descendant
          current = next;
          return next;
        }
        current = current.parent;
        if (inAttribute) {
          inAttribute = false;
          if ((next = ((ParentD2Node) current).firstChild) != null) {
            current = next;
            return next;
          }
        }
      }
      return null;
    }
  }

  protected static final class DescendantScanner implements Stream<D2Node> {
    D2Node current;

    D2Node root;

    boolean first;

    public DescendantScanner(D2Node root) {
      current = root;
      first = true;
      this.root = root;
    }

    @Override
    public void close() {
      current = null;
    }

    @Override
    public D2Node next() throws DocumentException {
      if (first) {
        first = false;
        return root;
      }
      D2Node next;
      if (current instanceof ParentD2Node && (next = ((ParentD2Node) current).firstChild) != null) {
        // try to descend to subtree
        current = next;
        return next;
      }

      while (current != root) {
        if ((next = current.sibling) != null) {
          // try to switch to sibling of descendant
          current = next;
          return next;
        }
        current = current.parent;
      }
      return null;
    }
  }

  @Override
  public Stream<D2Node> getSubtree() throws DocumentException {
    return new FragmentScanner(this);
  }

  protected ParentD2Node(ParentD2Node parent, int[] division) {
    super(parent, division);
  }

  @Override
  final void setFragmentID(int id) {
    fragmentID = id;
  }

  protected boolean hasAttribute(D2Node attribute) {
    return false;
  }

  @Override
  public Atomic getValue() throws DocumentException {
    StringBuilder buffer = new StringBuilder();
    try (Stream<D2Node> scanner = new DescendantScanner(this)) {
      D2Node descendant;
      while ((descendant = scanner.next()) != null) {
        if (descendant.getKind() == Kind.TEXT) {
          buffer.append(descendant.getValue());
        }
      }
    }

    return new Una(buffer.toString());
  }

  D2Node nextSiblingOf(D2Node node) {
    return node.sibling;
  }

  D2Node previousSiblingOf(D2Node node) {
    return node == firstChild ? null : node.previous;
  }

  void deleteChild(D2Node node) throws DocumentException {
    if (getKind() == Kind.DOCUMENT && node.getKind() == Kind.ELEMENT) {
      throw new DocumentException("The root element must not be deleted");
    }

    unlink(node);
  }

  private void unlink(D2Node node) {
    D2Node right = node.sibling;
    if (node == firstChild) {
      firstChild = right;
    } else {
      node.previous.sibling = right;
    }
    if (right != null) {
      right.previous = node.previous;
    } else if (firstChild != null) {
      firstChild.previous = node.previous;
    }
    node.detach();
  }

  /** Puts a new child between two neighbours. One of them can be missing. */
  private void link(D2Node left, D2Node child, D2Node right) {
    child.sibling = right;
    if (left == null) {
      child.previous = firstChild.previous;
      firstChild = child;
    } else {
      child.previous = left;
      left.sibling = child;
    }
    if (right == null) {
      firstChild.previous = child;
    } else {
      right.previous = child;
    }
  }

  D2Node insertChild(D2Node sibling, Kind kind, QNm name, Atomic value, boolean right, boolean mergeText)
      throws DocumentException {
    if (getKind() == Kind.DOCUMENT && kind == Kind.ELEMENT) {
      for (D2Node c = firstChild; c != null; c = c.sibling) {
        if (c.getKind() == Kind.ELEMENT) {
          throw new DocumentException("Document nodes must have only one root element");
        }
      }
    }

    if (firstChild == null) {
      firstChild = buildChild(null, null, kind, name, value);
      return firstChild.previous = firstChild;
    }
    D2Node ps = null;
    D2Node ns;
    if (sibling == null) {
      if (right) {
        // insert as last child
        ps = firstChild.previous;
        ns = null;
      } else {
        // insert as first child
        ns = firstChild;
      }
    } else {
      if (right) {
        // insert after sibling
        ps = sibling;
        ns = sibling.sibling;
      } else {
        // insert before sibling
        ns = sibling;
        ps = previousSiblingOf(sibling);
      }
    }

    if (mergeText && kind == Kind.TEXT) {
      // merge adjacent text nodes
      if (ps != null && ps.getKind() == Kind.TEXT) {
        String merged = ps.getValue().stringValue() + value.stringValue();
        if (ns != null && ns.getKind() == Kind.TEXT) {
          merged += ns.getValue().stringValue();
          deleteChild(ns);
        }
        ps.setValue(new Una(merged));
        return ps;
      }
      if (ns != null && ns.getKind() == Kind.TEXT) {
        ns.setValue(new Una(value.stringValue() + ns.getValue().stringValue()));
        return ns;
      }
    }

    int[] psd = ps != null ? ps.division : null;
    int[] nsd = ns != null ? ns.division : null;
    D2Node c = buildChild(psd, nsd, kind, name, value);
    link(ps, c, ns);
    return c;
  }

  private D2Node replaceChild(D2Node sibling, Kind kind, QNm name, Atomic value) throws DocumentException {
    if (getKind() == Kind.DOCUMENT && sibling != null && sibling.getKind() == Kind.ELEMENT && kind != Kind.ELEMENT) {
      throw new DocumentException("Cannot replace root element with of kind: %s", kind);
    }

    D2Node child = buildChild(sibling.division, kind, name, value);
    link(sibling, child, sibling.sibling);
    unlink(sibling);

    return child;
  }

  private D2Node buildChild(int[] prevSibling, int[] nextSibling, Kind kind, QNm name, Atomic value)
      throws DocumentException {
    int[] division = prevSibling != null
        ? nextSibling != null ? siblingBetween(prevSibling, nextSibling) : siblingAfter(prevSibling)
        : nextSibling != null ? siblingBefore(nextSibling) : FIRST;

    return buildChild(division, kind, name, value);
  }

  private D2Node buildChild(int[] division, Kind kind, QNm name, Atomic value) throws DocumentException {
    D2Node child;
    if (kind == Kind.ELEMENT) {
      child = new ElementD2Node(this, division, name);
    } else if (kind == Kind.TEXT) {
      child = new TextD2Node(this, division, value);
    } else if (kind == Kind.COMMENT) {
      child = new CommentD2Node(this, division, value);
    } else if (kind == Kind.PROCESSING_INSTRUCTION) {
      child = new PID2Node(this, division, name, value);
    } else {
      throw new DocumentException("Illegal child node kind: %s", kind);
    }

    return child;
  }

  @Override
  public D2Node append(Kind kind, QNm name, Atomic value) throws DocumentException {
    return insertChild(null, kind, name, value, true, !UpdateList.isTextNormalizationDeferred());
  }

  @Override
  public D2Node append(Node<?> child) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder(this, null, true);
    return copy(child, builder);
  }

  private D2Node copy(Node<?> source, D2NodeBuilder builder) {
    if (source.getKind() == Kind.ELEMENT && !source.getScope().defaultNS().equals(defaultNamespace())) {
      builder.keepDefaultNamespaces();
    }
    source.parse(builder);
    return builder.root();
  }

  private String defaultNamespace() {
    return this instanceof ElementD2Node element ? element.defaultNS() : "";
  }

  @Override
  public D2Node append(NodeSubtreeParser parser) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder(this, null, true);
    parser.parse(builder);
    return builder.root();
  }

  @Override
  public Stream<D2Node> getChildren() throws DocumentException {
    if (firstChild == null) {
      return new EmptyStream<>();
    }
    return new SiblingStream(firstChild);
  }

  @Override
  public D2Node getFirstChild() throws DocumentException {
    return firstChild;
  }

  @Override
  public D2Node getLastChild() throws DocumentException {
    return firstChild == null ? null : firstChild.previous;
  }

  @Override
  public boolean hasChildren() throws DocumentException {
    return firstChild != null;
  }

  @Override
  public boolean isAncestorOf(Node<?> node) {
    return node instanceof D2Node d2Node && d2Node.isInSubtreeOf(this);
  }

  @Override
  public boolean isAncestorOrSelfOf(Node<?> node) {
    return node == this || node instanceof D2Node d2Node && d2Node.isInSubtreeOf(this);
  }

  @Override
  public boolean isParentOf(Node<?> node) {
    return node != null && (node.isChildOf(this) || node.isAttributeOf(this));
  }

  @Override
  public D2Node prepend(Kind kind, QNm name, Atomic value) throws DocumentException {
    return insertChild(null, kind, name, value, false, !UpdateList.isTextNormalizationDeferred());
  }

  @Override
  public D2Node prepend(Node<?> child) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder(this, null, false);
    return copy(child, builder);
  }

  @Override
  public D2Node prepend(NodeSubtreeParser parser) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder(this, null, false);
    parser.parse(builder);
    return builder.root();
  }

  D2Node insertBefore(D2Node node, Kind kind, QNm name, Atomic value) throws DocumentException {
    return insertChild(node, kind, name, value, false, !UpdateList.isTextNormalizationDeferred());
  }

  D2Node insertBefore(D2Node node, Node<?> child) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder(this, node, false);
    return copy(child, builder);
  }

  D2Node insertBefore(D2Node node, NodeSubtreeParser parser) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder(this, node, false);
    parser.parse(builder);
    return builder.root();
  }

  D2Node insertAfter(D2Node node, Kind kind, QNm name, Atomic value) throws DocumentException {
    return insertChild(node, kind, name, value, true, !UpdateList.isTextNormalizationDeferred());
  }

  D2Node insertAfter(D2Node node, Node<?> child) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder(this, node, true);
    return copy(child, builder);
  }

  D2Node insertAfter(D2Node node, NodeSubtreeParser parser) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder(this, node, true);
    parser.parse(builder);
    return builder.root();

  }

  D2Node replace(D2Node node, Kind kind, QNm name, Atomic value) throws DocumentException {
    return replaceChild(node, kind, name, value);
  }

  D2Node replace(D2Node node, Node<?> child) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder() {
      @Override
      D2Node first(Kind kind, QNm name, Atomic value) throws DocumentException {
        return replace(node, kind, name, value);
      }
    };
    return copy(child, builder);
  }

  D2Node replace(D2Node node, NodeSubtreeParser parser) throws DocumentException {
    D2NodeBuilder builder = new D2NodeBuilder() {
      @Override
      D2Node first(Kind kind, QNm name, Atomic value) throws DocumentException {
        return replace(node, kind, name, value);
      }
    };
    parser.parse(builder);
    return builder.root();
  }
}
