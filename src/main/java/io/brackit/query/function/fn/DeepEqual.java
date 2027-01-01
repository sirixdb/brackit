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
package io.brackit.query.function.fn;

import java.util.Arrays;

import io.brackit.query.ErrorCode;
import io.brackit.query.atomic.AbstractNumeric;
import io.brackit.query.atomic.Atomic;
import io.brackit.query.atomic.Bool;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jdm.node.Node;
import io.brackit.query.module.StaticContext;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.function.AbstractFunction;
import io.brackit.query.jdm.DocumentException;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.Signature;
import io.brackit.query.jdm.Stream;

/**
 * @author Sebastian Baechle
 */
public class DeepEqual extends AbstractFunction {
  public DeepEqual(QNm name, Signature signature) {
    super(name, signature, true);
  }

  @Override
  public Sequence execute(StaticContext sctx, QueryContext ctx, Sequence[] args) throws QueryException {
    if (args.length == 3) {
      Str collation = (Str) args[2];

      if (!collation.stringValue().equals("http://www.w3.org/2005/xpath-functions/collation/codepoint")) {
        throw new QueryException(ErrorCode.ERR_UNSUPPORTED_COLLATION, "Unsupported collation: %s", collation);
      }
    }

    Sequence a = args[0];
    Sequence b = args[1];

    return deepEquals(a, b);
  }

  public static Bool deepEquals(Sequence a, Sequence b) throws QueryException {
    if (a == null) {
      if (b == null) {
        return Bool.TRUE;
      }
      try (final Iter it = b.iterate()) {
        return it.next() == null ? Bool.TRUE : Bool.FALSE;
      }
    } else if (b == null) {
      try (final Iter it = a.iterate()) {
        return it.next() == null ? Bool.TRUE : Bool.FALSE;
      }
    }

    // If both are items, compare them directly to preserve JSON item semantics
    // (arrays and objects should not equal their contents when iterated)
    if (a instanceof Item aItem && b instanceof Item bItem) {
      return deepEquals(aItem, bItem) ? Bool.TRUE : Bool.FALSE;
    }

    try (final Iter aIt = a.iterate(); final Iter bIt = b.iterate()) {
      Item aItem;
      Item bItem;
      while ((aItem = aIt.next()) != null) {
        bItem = bIt.next();
        if (!deepEquals(aItem, bItem)) {
          return Bool.FALSE;
        }
      }
      return bIt.next() == null ? Bool.TRUE : Bool.FALSE;
    }
  }

  private static boolean deepEquals(Item a, Item b) {
    if (a == null) {
      return b == null;
    }
    if (b == null) {
      return false;
    }
    if (a instanceof Atomic) {
      if (!(b instanceof Atomic)) {
        return false;
      }
      return atomicDeepEquals((Atomic) a, (Atomic) b);
    } else if (a instanceof Array) {
      if (!(b instanceof Array)) {
        return false;
      }
      return arrayDeepEquals((Array) a, (Array) b);
    } else if (a instanceof Object) {
      if (!(b instanceof Object)) {
        return false;
      }
      return objectDeepEquals((Object) a, (Object) b);
    } else if (a instanceof Node<?>) {
      if (!(b instanceof Node<?>)) {
        return false;
      }
      try {
        return nodeDeepEquals((Node<?>) a, (Node<?>) b);
      } catch (DocumentException e) {
        throw new QueryException(e, ErrorCode.BIT_DYN_DOCUMENT_ACCESS_ERROR);
      }
    }
    return false;
  }

  private static boolean nodeDeepEquals(Node<?> a, Node<?> b) {
    Kind aKind = a.getKind();
    if (aKind != b.getKind()) {
      return false;
    }

    if (aKind == Kind.ELEMENT) {
      if (!a.getName().equals(b.getName())) {
        return false;
      }

      // TODO For schema support add typing details from
      // XQuery 1.0 and XPath 2.0 Functions: 15.3.1 fn:deep-equal
      if (!attributesDeepEqual(a, b).bool) {
        return false;
      }

      return childrenDeepEqual(a, b);
    }
    if (aKind == Kind.ATTRIBUTE) {
      // TODO Type support requires comparison of typed value not string
      // value
      return a.getName().equals(b.getName()) && a.getValue().equals(b.getValue());
    }
    if (aKind == Kind.TEXT || aKind == Kind.COMMENT) {
      return a.getValue().equals(b.getValue());
    }
    if (aKind == Kind.DOCUMENT) {
      return childrenDeepEqual(a, b);
    }
    if (aKind == Kind.PROCESSING_INSTRUCTION) {
      return a.getName().equals(b.getName()) && a.getValue().equals(b.getValue());
    }
    throw new QueryException(ErrorCode.BIT_DYN_RT_ILLEGAL_STATE_ERROR, "Unexpected node kind: '%s'", aKind);
  }

  private static boolean childrenDeepEqual(Node<?> a, Node<?> b) {
    // Comments/PIs are ignored by fn:deep-equal. Skip them on EACH side independently —
    // the old loops only ran while BOTH cursors were non-null, so deep-equal(<x/>,
    // <x><!--c--></x>) saw the un-skipped trailing comment and returned false.
    Node<?> aChild = skipIgnorableSiblings(a.getFirstChild());
    Node<?> bChild = skipIgnorableSiblings(b.getFirstChild());

    while (aChild != null && bChild != null) {
      if (!nodeDeepEquals(aChild, bChild)) {
        return false;
      }
      aChild = skipIgnorableSiblings(aChild.getNextSibling());
      bChild = skipIgnorableSiblings(bChild.getNextSibling());
    }

    return aChild == null && bChild == null;
  }

  private static Node<?> skipIgnorableSiblings(Node<?> n) {
    while (n != null && n.getKind() != Kind.ELEMENT && n.getKind() != Kind.TEXT) {
      n = n.getNextSibling();
    }
    return n;
  }

  private static Bool attributesDeepEqual(Node<?> a, Node<?> b) throws DocumentException {
    Stream<? extends Node<?>> aAttributes = a.getAttributes();
    Node<?>[] allAAttributes = new Node<?>[0];
    int aSize = 0;

    try {
      Node<?> att;
      while ((att = aAttributes.next()) != null) {
        if (aSize == allAAttributes.length) {
          allAAttributes = Arrays.copyOf(allAAttributes, allAAttributes.length * 3 / 2 + 1);
        }
        allAAttributes[aSize++] = att;
      }
    } finally {
      aAttributes.close();
    }

    Stream<? extends Node<?>> bAttributes = b.getAttributes();
    int bSize = 0;

    try {
      Node<?> bAttribute;
      boolean match;
      while ((bAttribute = bAttributes.next()) != null) {
        match = false;
        bSize++;

        for (int i = 0; i < aSize; i++) {
          Node<?> aAttribute = allAAttributes[i];

          // TODO Type support requires comparison of typed value not
          // string value
          if (aAttribute.getName().equals(bAttribute.getName()) && aAttribute.getValue()
                                                                             .equals(bAttribute.getValue())) {
            match = true;
            break;
          }
        }

        if (!match) {
          return Bool.FALSE;
        }
      }
    } finally {
      bAttributes.close();
    }

    return aSize == bSize ? Bool.TRUE : Bool.FALSE;
  }

  private static boolean arrayDeepEquals(Array a, Array b) {
    int len = a.len();
    if (len != b.len()) {
      return false;
    }
    for (int i = 0; i < len; i++) {
      Sequence aVal = a.at(i);
      Sequence bVal = b.at(i);
      if (deepEquals(aVal, bVal) == Bool.FALSE) {
        return false;
      }
    }
    return true;
  }

  private static boolean objectDeepEquals(Object a, Object b) {
    int len = a.len();
    if (len != b.len()) {
      return false;
    }
    for (int i = 0; i < len; i++) {
      QNm name = a.name(i);
      Sequence aVal = a.value(i);
      Sequence bVal = b.get(name);
      if (bVal == null) {
        if (aVal != null) {
          return false;
        }
      } else if (deepEquals(aVal, bVal) == Bool.FALSE) {
        return false;
      }
    }
    return true;
  }

  private static boolean atomicDeepEquals(Atomic a, Atomic b) throws QueryException {
    try {
      // F&O 3.1 §14.2.3: unlike for the operator eq, NaN is equal to itself here
      return a.eq(b) || AbstractNumeric.isNaN(a) && AbstractNumeric.isNaN(b);
    } catch (QueryException e) {
      if (e.getCode().eq(ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE)) {
        return false;
      }
      throw e;
    }
  }
}