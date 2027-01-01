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

import java.util.List;

import io.brackit.query.atomic.Atomic;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.module.Namespaces;
import io.brackit.query.module.StaticContext;
import io.brackit.query.util.Whitespace;
import io.brackit.query.ErrorCode;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.Stream;
import io.brackit.query.jdm.Type;
import io.brackit.query.jdm.XMLChar;
import io.brackit.query.jdm.node.Node;

/**
 * Abstract base for expressions that have to construct computed nodes as
 * defined in XQuery 1.0: 3.7.3 Computed Constructors
 *
 * @author Sebastian Baechle
 */
public abstract class ConstructedNodeBuilder {
  /** How nodes get into a parent, which is an argument so that a constructor needs no object to hold it. */
  protected interface ContentSink<T> {
    void addAttribute(T parent, Node<?> attribute) throws QueryException;

    Node<?> addNode(T parent, Node<?> node) throws QueryException;
  }

  protected static final ContentSink<Node<?>> ELEMENT = new ContentSink<>() {
    @Override
    public void addAttribute(Node<?> element, Node<?> attribute) {
      element.setAttribute(attribute);
    }

    @Override
    public Node<?> addNode(Node<?> element, Node<?> node) {
      return element.append(node);
    }
  };

  protected static final ContentSink<List<Node<?>>> LIST = new ContentSink<>() {
    @Override
    public void addAttribute(List<Node<?>> nodes, Node<?> attribute) {
      nodes.add(attribute);
    }

    @Override
    public Node<?> addNode(List<Node<?>> nodes, Node<?> node) {
      nodes.add(node);
      return node;
    }
  };

  protected Node<?> copy(QueryContext ctx, Node<?> source) {
    return ctx.getNodeFactory().copy(source);
  }

  /**
   * Adds the items of an enclosed expression as content. Adjacent atomic values are one text, with a blank between each
   * pair of them, and a text of length zero is no content (XQuery 3.1 §3.9.1.3).
   */
  protected <T> void buildContentSequence(QueryContext ctx, ContentSink<T> sink, T parent, Sequence source) {
    if (source == null) {
      return;
    }
    if (source instanceof Node<?> node) {
      addNodeContent(sink, parent, node, null);
    } else if (source instanceof Item item) {
      final String value = ((Atomic) item).stringValue();
      if (!value.isEmpty()) {
        addText(ctx, sink, parent, value);
      }
    } else {
      addItems(ctx, sink, parent, source);
    }
  }

  private <T> void addItems(QueryContext ctx, ContentSink<T> sink, T parent, Sequence source) {
    Node<?> prevSibling = null;
    try (Iter s = source.iterate()) {
      Item next = s.next();
      while (next != null) {
        if (next instanceof Node<?> node) {
          prevSibling = addNodeContent(sink, parent, node, prevSibling);
          next = s.next();
        } else {
          final String value = ((Atomic) next).stringValue();
          StringBuilder text = null;
          while ((next = s.next()) != null && !(next instanceof Node<?>)) {
            text = text == null ? new StringBuilder(value) : text;
            text.append(' ').append(((Atomic) next).stringValue());
          }
          if (text != null || !value.isEmpty()) {
            prevSibling = addText(ctx, sink, parent, text == null ? value : text.toString());
          }
        }
      }
    }
  }

  private static <T> Node<?> addText(QueryContext ctx, ContentSink<T> sink, T parent, String value) {
    return sink.addNode(parent, ctx.getNodeFactory().text(new Str(value)));
  }

  private static <T> Node<?> addNodeContent(ContentSink<T> sink, T parent, Node<?> contentNode, Node<?> prevSibling) {
    final Kind kind = contentNode.getKind();
    if (kind == Kind.ATTRIBUTE) {
      if (prevSibling != null) {
        throw new QueryException(ErrorCode.ERR_TYPE_CONTENT_SEQUENCE_ATTRIBUTE_FOLLOWING_NON_ATTRIBUTE);
      }
      sink.addAttribute(parent, contentNode);
      return null;
    }
    if (kind == Kind.DOCUMENT) {
      Node<?> last = prevSibling;
      try (Stream<? extends Node<?>> children = contentNode.getChildren()) {
        Node<?> child;
        while ((child = children.next()) != null) {
          last = sink.addNode(parent, child);
        }
      }
      return last;
    }
    if (kind == Kind.TEXT && contentNode.getValue().stringValue().isEmpty()) {
      return prevSibling;
    }
    return sink.addNode(parent, contentNode);
  }

  /**
   * The values of the content as one string, with a blank between each pair of them.
   *
   * @return null if the content has no value
   */
  protected String buildTextContent(Sequence source) {
    if (source == null) {
      return null;
    }
    if (source instanceof Item) {
      return ((Item) source).atomize().stringValue();
    }
    StringBuilder buf = new StringBuilder();
    try (Iter it = source.iterate()) {
      Item item = it.next();
      if (item == null) {
        return null;
      }
      buf.append(item.atomize().stringValue());
      while ((item = it.next()) != null) {
        buf.append(' ');
        buf.append(item.atomize().stringValue());
      }
    }
    return buf.toString();
  }

  protected String buildAttributeContent(Sequence content) {
    if (content == null) {
      return "";
    }
    // optimized value construction for single item case
    if (content instanceof Item) {
      return ((Item) content).atomize().stringValue();
    } else {
      Item next;
      try (Iter s = content.iterate()) {
        String stringValue = "";
        if ((next = s.next()) != null) {
          stringValue = next.atomize().stringValue();
          if ((next = s.next()) != null) {
            StringBuilder builder = new StringBuilder();
            while (next != null) {
              builder.append(" ");
              builder.append(next.atomize().stringValue());
              next = s.next();
            }
            stringValue += builder.toString();
          }
        }
        return stringValue;
      }
    }
  }

  protected QNm buildElementName(StaticContext ctx, Item name) {
    if (name == null) {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
    }

    Atomic atomicName = name.atomize();
    Type nameType = atomicName.type();

    if (nameType.instanceOf(Type.QNM)) {
      return (QNm) name;
    } else if (nameType.instanceOf(Type.STR) || nameType.instanceOf(Type.UNA)) {
      return expandName(ctx, atomicName.stringValue(), ctx.getNamespaces().getDefaultElementNamespace());
    } else {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
    }
  }

  protected QNm buildAttributeName(StaticContext ctx, Item name) {
    if (name == null) {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
    }

    Atomic atomicName = name.atomize();
    Type nameType = atomicName.type();

    final QNm qnm;
    if (nameType.instanceOf(Type.QNM)) {
      qnm = (QNm) name;
    } else if (nameType.instanceOf(Type.STR) || nameType.instanceOf(Type.UNA)) {
      qnm = expandName(ctx, atomicName.stringValue(), null);
    } else {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
    }
    if (!isAttributeName(qnm)) {
      throw new QueryException(ErrorCode.ERR_ILLEGAL_NAME_OF_CONSTRUCTED_ATTRIBUTE,
                               "Illegal name of an attribute: '%s' in namespace '%s'",
                               qnm,
                               qnm.getNamespaceURI());
    }
    return qnm;
  }

  /** The expanded name for a string, which keeps its prefix. */
  private static QNm expandName(StaticContext ctx, String string, String defaultNamespace) {
    final String lexical = Whitespace.collapse(Whitespace.normalizeXML11(string));
    if (!XMLChar.isQName(lexical)) {
      throw new QueryException(ErrorCode.ERR_UNKNOWN_NS_PREFIX_IN_COMP_CONSTR, "Illegal QName: '%s'", lexical);
    }
    final int colon = lexical.indexOf(':');
    if (colon == -1) {
      return new QNm(defaultNamespace, null, lexical);
    }
    final String prefix = lexical.substring(0, colon);
    final String uri = ctx.getNamespaces().resolve(prefix);
    if (uri == null) {
      throw new QueryException(ErrorCode.ERR_UNKNOWN_NS_PREFIX_IN_COMP_CONSTR,
                               "Statically unknown namespace prefix in a computed name: '%s'",
                               prefix);
    }
    return new QNm(uri, prefix, lexical.substring(colon + 1));
  }

  /** XQDY0044: an attribute is not a namespace declaration, and xml is bound to its own namespace only. */
  protected static boolean isAttributeName(QNm name) {
    final String prefix = name.getPrefix();
    final String uri = name.getNamespaceURI();
    if (prefix.equals(Namespaces.XMLNS_PREFIX) || uri.equals(Namespaces.XMLNS_NSURI)) {
      return false;
    }
    if (prefix.isEmpty() && uri.isEmpty()) {
      return !name.getLocalName().equals(Namespaces.XMLNS_PREFIX);
    }
    return prefix.equals(Namespaces.XML_PREFIX) == uri.equals(Namespaces.XML_NSURI);
  }

  protected QNm buildPITarget(Item item) {

    if (item == null) {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Empty target in processing instruction");
    }

    Atomic atomic = item.atomize();
    Type type = atomic.type();
    QNm target;

    if (type == Type.NCN) {
      target = new QNm(atomic.stringValue());
    } else if (type == Type.STR || type == Type.UNA) {
      String ncname = atomic.stringValue();
      ncname = Whitespace.normalizeXML11(ncname);
      ncname = Whitespace.collapse(ncname);
      if (!XMLChar.isNCName(ncname)) {
        throw new QueryException(ErrorCode.ERR_PI_TARGET_CAST_TO_NCNAME,
                                 "Cast target of processing instruction to xs:NCName failed: %s",
                                 ncname);
      }
      target = new QNm(ncname);
    } else {
      throw new QueryException(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE, "Invalid target in processing instruction");
    }

    if (target.getLocalName().toLowerCase().equals("xml")) {
      throw new QueryException(ErrorCode.ERR_PI_TARGET_IS_XML,
                               "Illegal NCName in processing instruction: '%s'",
                               target);
    }
    return target;
  }

  protected String buildPIContent(Sequence s) {
    final String content = buildTextContent(s);
    return content == null ? "" : checkPIContent(content);
  }

  /** The content without leading whitespace, which would be taken for the separator after the target. */
  protected static String checkPIContent(String content) {
    if (content.contains("?>")) {
      throw new QueryException(ErrorCode.ERR_PI_WOULD_CONTAIN_ILLEGAL_STRING,
                               "Content expression of processing instruction illegal string '?>'",
                               content);
    }
    return Whitespace.trimBoundaryWS(content, true, false);
  }
}