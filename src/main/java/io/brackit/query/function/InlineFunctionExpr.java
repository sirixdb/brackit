/*
 * [New BSD License]
 * Copyright (c) 2011-2022, Brackit Project Team <info@brackit.org>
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
package io.brackit.query.function;

import java.util.Arrays;

import io.brackit.query.QueryContext;
import io.brackit.query.Tuple;
import io.brackit.query.jdm.*;
import io.brackit.query.util.ExprUtil;
import io.brackit.query.QueryException;
import io.brackit.query.module.StaticContext;

/**
 * @author Johannes Lichtenberger
 */
public class InlineFunctionExpr implements Expr {
  private final Function function;

  private final Expr[] captured;

  /** An inline function with the values that the variables around it had when it was created. */
  private static final class Closure extends AbstractFunction {
    private final Function function;

    private final Sequence[] values;

    Closure(Function function, Sequence[] values) {
      super(function.getName(), function.getSignature(), false, function.isUpdating());
      this.function = function;
      this.values = values;
    }

    @Override
    public Sequence execute(StaticContext sctx, QueryContext ctx, Sequence[] args) throws QueryException {
      final Sequence[] all = Arrays.copyOf(values, values.length + args.length);
      System.arraycopy(args, 0, all, values.length, args.length);
      return function.execute(sctx, ctx, all);
    }
  }

  /**
   * @param function the function, which finds the values of the captured variables in front of its arguments
   * @param captured the variables around the function that it uses
   */
  public InlineFunctionExpr(Function function, Expr... captured) throws QueryException {
    this.function = function;
    this.captured = captured;
  }

  public Signature getSignature() {
    return function.getSignature();
  }

  @Override
  public Sequence evaluate(QueryContext ctx, Tuple tuple) throws QueryException {
    if (captured.length == 0) {
      return function;
    }
    final Sequence[] values = new Sequence[captured.length];
    for (int i = 0; i < values.length; i++) {
      values[i] = captured[i].evaluate(ctx, tuple);
    }
    return new Closure(function, values);
  }

  @Override
  public Item evaluateToItem(QueryContext ctx, Tuple tuple) throws QueryException {
    return ExprUtil.asItem(evaluate(ctx, tuple));
  }

  @Override
  public boolean isUpdating() {
    return function.isUpdating();
  }

  @Override
  public boolean isVacuous() {
    return false;
  }

  public String toString() {
    return function.toString();
  }
}