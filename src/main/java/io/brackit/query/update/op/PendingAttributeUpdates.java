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
package io.brackit.query.update.op;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Scope;
import io.brackit.query.jdm.Stream;
import io.brackit.query.jdm.node.Node;

/**
 * The pending updates of names and attributes, which are checked against the state after all of them (XQuery Update 1.0
 * §3.2.2): an element may have two attributes of one name while the updates are applied, but not afterwards.
 */
public final class PendingAttributeUpdates {
  /** The attributes that an update deletes or replaces. */
  private final Set<Node<?>> removed = new HashSet<>();

  private final Map<Node<?>, QNm> renamed = new HashMap<>();

  /** The names of the attributes that are inserted into an element; empty if its attributes are only renamed. */
  private final Map<Node<?>, List<QNm>> inserted = new LinkedHashMap<>();

  /** The namespaces that the new names bind at an element. */
  private final Map<Node<?>, Map<String, String>> bindings = new HashMap<>();

  private final List<UpdateOp> deletes = new ArrayList<>();

  private final List<UpdateOp> renames = new ArrayList<>();

  private final List<UpdateOp> inserts = new ArrayList<>();

  private final List<UpdateOp> others = new ArrayList<>();

  private PendingAttributeUpdates() {
  }

  /**
   * The updates in an order in which no attribute meets another one of its name that does not stay.
   *
   * @throws QueryException XUDY0021, XUDY0023 or XUDY0024 before any update is applied
   */
  public static List<UpdateOp> inOrder(List<UpdateOp> ops) {
    final var updates = new PendingAttributeUpdates();
    for (final UpdateOp op : ops) {
      updates.add(op);
    }
    return updates.others.size() == ops.size() ? ops : updates.inOrder();
  }

  private void add(UpdateOp op) {
    if (op.getTarget() instanceof Node<?> target) {
      final boolean isAttribute = target.getKind() == Kind.ATTRIBUTE;
      if (op instanceof InsertAttributesOp insert) {
        insert(insert);
        return;
      }
      if (op instanceof RenameOp rename && (isAttribute || target.getKind() == Kind.ELEMENT)) {
        rename(rename, target, isAttribute);
        return;
      }
      if (op instanceof ReplaceNodeOp replace && isAttribute) {
        remove(target, new DeleteOp(target));
        insert(new InsertAttributesOp(target.getParent(), replace));
        return;
      }
      if (op instanceof DeleteOp && isAttribute) {
        remove(target, op);
        return;
      }
    }
    others.add(op);
  }

  private void remove(Node<?> attribute, UpdateOp delete) {
    if (removed.add(attribute)) {
      deletes.add(delete);
    }
  }

  private void rename(RenameOp op, Node<?> target, boolean isAttribute) {
    renames.add(op);
    if (!isAttribute) {
      bind(target, op.getName());
      return;
    }
    renamed.put(target, op.getName());
    final Node<?> element = target.getParent();
    if (element != null) {
      inserted.computeIfAbsent(element, e -> new ArrayList<>());
      bindAttribute(element, op.getName());
    }
  }

  private void insert(InsertAttributesOp op) {
    inserts.add(op);
    final List<QNm> names = inserted.computeIfAbsent(op.getTarget(), e -> new ArrayList<>());
    for (int i = 0; i < op.size(); i++) {
      final QNm name = op.content(i).getName();
      names.add(name);
      bindAttribute(op.getTarget(), name);
    }
  }

  /** An attribute without a prefix binds nothing. */
  private void bindAttribute(Node<?> element, QNm name) {
    if (!name.getPrefix().isEmpty()) {
      bind(element, name);
    }
  }

  private void bind(Node<?> element, QNm name) {
    final String prefix = name.getPrefix();
    final String uri = name.getNamespaceURI();
    final String other = bindings.computeIfAbsent(element, e -> new HashMap<>()).putIfAbsent(prefix, uri);
    if (other != null && !other.equals(uri)) {
      throw new QueryException(ErrorCode.ERR_UPDATE_CONFLICTING_NEW_NAMESPACES,
                               "Two updates of an element bind the prefix '%s' to '%s' and '%s'",
                               prefix,
                               other,
                               uri);
    }
    final Scope scope = element.getScope();
    final String inScope = scope == null ? null : scope.resolvePrefix(prefix);
    // an element without a default namespace has no binding for the empty prefix
    if (inScope != null && !inScope.equals(uri) && !(prefix.isEmpty() && inScope.isEmpty())) {
      throw new QueryException(ErrorCode.ERR_UPDATE_NAMESPACE_CONFLICT,
                               "The prefix '%s' of the new name is bound to '%s' and cannot be bound to '%s'",
                               prefix,
                               inScope,
                               uri);
    }
  }

  private List<UpdateOp> inOrder() {
    inserted.forEach(this::checkNames);
    final List<UpdateOp> names = new ArrayList<>(renames.size() + inserts.size());
    for (final UpdateOp rename : renames) {
      if (!removed.contains(rename.getTarget())) {
        names.add(rename);
      }
    }
    names.addAll(inserts);
    if (bindings.size() > 1) {
      // the new namespaces of an element must not be taken for ones that its descendants had before
      names.sort(Comparator.comparingInt((UpdateOp op) -> depth((Node<?>) op.getTarget())).reversed());
    }
    final List<UpdateOp> ordered = new ArrayList<>(deletes);
    ordered.addAll(names);
    for (final UpdateOp op : others) {
      if (!removed.contains(op.getTarget())) {
        ordered.add(op);
      }
    }
    return ordered;
  }

  private void checkNames(Node<?> element, List<QNm> newNames) {
    final Set<QNm> names = new HashSet<>();
    try (Stream<? extends Node<?>> attributes = element.getAttributes()) {
      Node<?> attribute;
      while ((attribute = attributes.next()) != null) {
        if (!removed.contains(attribute)) {
          final QNm newName = renamed.get(attribute);
          checkName(names, newName == null ? attribute.getName() : newName);
        }
      }
    }
    for (final QNm name : newNames) {
      checkName(names, name);
    }
  }

  private static void checkName(Set<QNm> names, QNm name) {
    if (!names.add(name)) {
      throw new QueryException(ErrorCode.ERR_UPDATE_RESULT_IS_INVALID,
                               "The updates would give an element two attributes '%s'",
                               name);
    }
  }

  private static int depth(Node<?> node) {
    int depth = 0;
    for (Node<?> parent = node.getParent(); parent != null; parent = parent.getParent()) {
      depth++;
    }
    return depth;
  }
}
