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
package io.brackit.query.compiler.analyzer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.brackit.query.atomic.QNm;
import io.brackit.query.compiler.AST;
import io.brackit.query.compiler.XQ;
import io.brackit.query.function.fn.Collection;
import io.brackit.query.function.fn.Doc;
import io.brackit.query.function.fn.Reverse;
import io.brackit.query.function.json.JSONParse;
import io.brackit.query.jdm.Function;
import io.brackit.query.jdm.type.AtomicType;
import io.brackit.query.jdm.type.ItemType;
import io.brackit.query.jdm.type.NodeType;
import io.brackit.query.module.Functions;

/**
 * Finds the updates whose content cannot contain an object or array that one of the updates of the query changes, so
 * that it does not have to be searched for them when the updates are applied.
 * <p>
 * An object or array is either created by an expression of the query, or it existed before. The value of an expression
 * can only contain what the expressions inside of it create, and what the variables, functions and context item that
 * it refers to give it. Content that refers to nothing from outside of the query is therefore unrelated to all data
 * that existed before, which are the usual targets, and to each target in which none of its expressions occurs.
 * </p>
 * <p>
 * This needs that no update is applied while the query runs, because then an older object could contain a newer one.
 * If a <code>copy</code> expression could do so, or if the query calls a function that could update, no content is
 * taken to be unrelated.
 * </p>
 */
public final class UnrelatedContent {
  /** The property of an update whose content is unrelated to all targets. */
  public static final String PROPERTY = "unrelatedContent";

  private final Functions functions;

  /** The expressions that give the variables their values, for the variables whose values are known. */
  private final Map<QNm, List<AST>> bindings = new HashMap<>();
  private final List<AST> updates = new ArrayList<>();
  private final List<AST> calls = new ArrayList<>();
  private final Set<AST> targetExprs = Collections.newSetFromMap(new IdentityHashMap<>());
  private boolean unknownUpdates;

  private UnrelatedContent(Functions functions) {
    this.functions = functions;
  }

  /** Marks the updates of a main module, whose names have been resolved. */
  public static void mark(AST module, Functions functions) {
    new UnrelatedContent(functions).mark(module);
  }

  private void mark(AST module) {
    collect(module, false);
    if (updates.isEmpty() || unknownUpdates || calls.stream().anyMatch(call -> function(call).isUpdating())) {
      return;
    }
    for (final AST update : updates) {
      final Origins target = new Origins();
      target.addValueOf(target(update));
      if (target.unknown) {
        return;
      }
      targetExprs.addAll(target.exprs);
    }
    for (final AST update : updates) {
      final AST content = content(update);
      if (content != null) {
        final Origins origins = new Origins();
        origins.addValueOf(content);
        if (!origins.unknown && !origins.outside && origins.exprs.stream().noneMatch(targetExprs::contains)) {
          update.setProperty(PROPERTY, Boolean.TRUE);
        }
      }
    }
  }

  private static AST target(AST update) {
    final int type = update.getType();
    return update.getChild(type == XQ.InsertJsonExpr || type == XQ.AppendJsonExpr ? 1 : 0);
  }

  private static AST content(AST update) {
    return switch (update.getType()) {
      case XQ.InsertJsonExpr, XQ.AppendJsonExpr -> update.getChild(0);
      case XQ.ReplaceJsonExpr -> update.getChild(1);
      default -> null;
    };
  }

  private void collect(AST node, boolean inTransform) {
    switch (node.getType()) {
      case XQ.InsertJsonExpr, XQ.AppendJsonExpr, XQ.ReplaceJsonExpr, XQ.DeleteJsonExpr, XQ.RenameJsonExpr -> {
        updates.add(node);
        unknownUpdates |= inTransform;
      }
      case XQ.DynamicFunctionCallExpr, XQ.ContextItemDeclaration, XQ.ModuleImport -> unknownUpdates = true;
      case XQ.FunctionCall -> calls.add(node);
      case XQ.TypedVariableDeclaration -> {
        if (node.getParent().getType() == XQ.Prolog) {
          bind(node, List.of(node));
        }
      }
      case XQ.LetClause, XQ.QuantifiedBinding -> bind(node.getChild(0), List.of(node.getChild(1)));
      case XQ.ForClause -> {
        bind(node.getChild(0), List.of(node.getLastChild()));
        for (int i = 1; i < node.getChildCount() - 1; i++) {
          if (node.getChild(i).getType() == XQ.TypedVariableBinding) {
            bind(node.getChild(i), List.of()); // the position
          }
        }
      }
      case XQ.CopyVariableBinding -> bind(node, List.of()); // a node
      case XQ.CountClause -> bind(node.getChild(0), List.of());
      default -> {
      }
    }
    for (int i = 0; i < node.getChildCount(); i++) {
      collect(node.getChild(i), inTransform || node.getType() == XQ.TransformExpr);
    }
  }

  private void bind(AST declaration, List<AST> values) {
    for (int i = 0; i < declaration.getChildCount(); i++) {
      if (declaration.getChild(i).getType() == XQ.Variable) {
        bindings.put((QNm) declaration.getChild(i).getValue(), values);
      }
    }
  }

  private Function function(AST call) {
    return functions.resolve((QNm) call.getValue(), call.getChildCount());
  }

  /** What the objects and arrays in the value of an expression can come from. */
  private final class Origins {
    final Set<AST> exprs = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<QNm> variables = new HashSet<>();
    boolean outside;
    boolean unknown;

    void addValueOf(AST expr) {
      switch (expr.getType()) {
        case XQ.VariableRef -> addVariable((QNm) expr.getValue());
        case XQ.ExternalVariable -> outside = true;
        case XQ.ContextItemExpr -> addContextItem(expr);
        case XQ.FunctionCall -> addCall(expr);
        case XQ.ArithmeticExpr, XQ.ComparisonExpr, XQ.AndExpr, XQ.OrExpr, XQ.StringConcatExpr, XQ.RangeExpr,
            XQ.CastExpr, XQ.CastableExpr, XQ.InstanceofExpr, XQ.QuantifiedExpr -> {
          // atomic items
        }
        case XQ.DirElementConstructor, XQ.CompElementConstructor, XQ.CompAttributeConstructor, XQ.CompTextConstructor,
            XQ.CompCommentConstructor, XQ.CompPIConstructor, XQ.CompDocumentConstructor -> {
          // nodes
        }
        case XQ.Predicate -> {
          // a condition, which is no part of the value
        }
        case XQ.FlowrExpr -> addValueOf(expr.getLastChild()); // what it returns
        case XQ.IfExpr -> {
          addValueOf(expr.getChild(1));
          addValueOf(expr.getChild(2));
        }
        default -> addAll(expr);
      }
    }

    private void addAll(AST expr) {
      exprs.add(expr);
      for (int i = 0; i < expr.getChildCount(); i++) {
        addValueOf(expr.getChild(i));
      }
    }

    private void addVariable(QNm name) {
      if (variables.add(name)) {
        final List<AST> values = bindings.get(name);
        if (values == null) {
          unknown = true; // a parameter, for example
        } else {
          for (final AST value : values) {
            addValueOf(value);
          }
        }
      }
    }

    private void addContextItem(AST expr) {
      for (AST child = expr, parent; (parent = child.getParent()) != null; child = parent) {
        final int type = parent.getType();
        final boolean focus = type == XQ.FilterExpr || type == XQ.PathExpr || type == XQ.MapExpr;
        if (focus && child != parent.getChild(0) || type == XQ.FunctionDecl || type == XQ.InlineFuncItem) {
          unknown = true;
          return;
        }
      }
      outside = true;
    }

    private void addCall(AST call) {
      final Function function = function(call);
      final ItemType type = function.getSignature().getResultType().getItemType();
      if (type instanceof AtomicType || type instanceof NodeType && !function.isBuiltIn()) {
        return;
      }
      if (function instanceof Doc || function instanceof Collection
          || function instanceof io.brackit.query.function.json.Doc
          || function instanceof io.brackit.query.function.json.Collection) {
        outside = true;
      } else if (function instanceof JSONParse || function.getClass().getPackage() == Reverse.class.getPackage()) {
        // the other functions of fn return their arguments, parts of them or new items
        addAll(call);
      } else {
        unknown = true;
      }
    }
  }
}
