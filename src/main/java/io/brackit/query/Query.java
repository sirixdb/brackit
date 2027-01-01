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
package io.brackit.query;

import java.io.PrintStream;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

import io.brackit.query.jdm.Expr;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.module.Module;
import io.brackit.query.operator.TupleImpl;
import io.brackit.query.sequence.ItemSequence;
import io.brackit.query.update.UpdateList;
import io.brackit.query.util.Cfg;
import io.brackit.query.util.serialize.Serializer;
import io.brackit.query.util.serialize.StringSerializer;
import io.brackit.query.compiler.CompileChain;

/**
 * @author Sebastian Baechle
 */
public class Query {
  public static final String DEBUG_CFG = "org.brackit.xquery.debug";
  public static final String DEBUG_DIR_CFG = "org.brackit.xquery.debugDir"; // Must end with a slash
  public static boolean DEBUG = Cfg.asBool(DEBUG_CFG, false);
  public static String DEBUG_DIR = Cfg.asString(DEBUG_DIR_CFG, "debug/");

  private final Module module;
  private boolean prettyPrint;

  public Query(Module module) {
    this.module = module;
  }

  public Query(String query) {
    this.module = new CompileChain().compile(query);
  }

  public Query(CompileChain chain, String query) {
    this.module = chain.compile(query);
  }

  public Module getModule() {
    return module;
  }

  public Sequence execute(QueryContext ctx) {
    return run(ctx, true);
  }

  public Sequence evaluate(QueryContext ctx) {
    return run(ctx, false);
  }

  private Sequence run(QueryContext ctx, boolean lazy) {
    Expr body = module.getBody();
    if (body == null) {
      throw new QueryException(ErrorCode.BIT_DYN_INT_ERROR, "Module does not contain a query body.");
    }
    QueryExecution execution = new QueryExecution(ctx);
    int pendingBefore = UpdateList.countPending(ctx);
    try {
      return run(ctx, body, execution, lazy);
    } catch (Throwable e) {
      // A query that fails changes nothing, neither now nor with the next query of the same context.
      UpdateList.dropPending(ctx, pendingBefore);
      throw e;
    }
  }

  private static Sequence run(QueryContext ctx, Expr body, QueryExecution execution, boolean lazy) {
    Sequence result = execution.bind(execution.call(() -> body.evaluate(ctx, new TupleImpl())));

    if (!lazy || body.isUpdating()) {
      // iterate possibly lazy result sequence to "pull-in" all pending updates
      if (result != null && !(result instanceof Item)) {
        final List<Item> items = body.isUpdating() ? new ArrayList<>() : null;
        try (Iter it = result.iterate()) {
          for (Item item; (item = it.next()) != null;) {
            if (items != null) {
              items.add(item);
            }
          }
        }
        if (items != null) {
          // the sequence would evaluate the updates again, and on the changed data
          result = new ItemSequence(items.toArray(new Item[0]));
        }
      }
      try {
        execution.run(ctx::applyUpdates);
      } finally {
        // applied once, also if the context serves another query
        ctx.setUpdateList(null);
      }
    }

    return result;
  }

  public void serialize(QueryContext ctx, PrintStream out) {
    serialize(ctx, new PrintWriter(out));
  }

  public void serialize(QueryContext ctx, PrintWriter out) {
    Sequence result = run(ctx, true);
    if (result == null) {
      return;
    }
    try (StringSerializer serializer = new StringSerializer(out)) {
      serializer.setFormat(prettyPrint);
      serializer.serialize(result);
    }
  }

  public void serialize(QueryContext ctx, Serializer serializer) {
    Sequence result = run(ctx, true);
    if (result == null) {
      return;
    }
    try (serializer) {
      serializer.serialize(result);
    }
  }

  public boolean isPrettyPrint() {
    return prettyPrint;
  }

  public Query prettyPrint() {
    this.prettyPrint = true;
    return this;
  }
}
