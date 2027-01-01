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
package io.brackit.query.update.json.op;

import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.update.op.OpType;

/**
 * @author Johannes Lichtenberger
 */
public class ReplaceRecordValueOp implements ObjectUpdateOp, ContentOp {
  private final Object target;

  private final QNm field;

  private Sequence value;

  public ReplaceRecordValueOp(Object target, QNm field, Sequence value) {
    this.target = target;
    this.field = field;
    this.value = value;
  }

  /** The update for content that cannot contain an object or array that one of the updates changes. */
  public static ReplaceRecordValueOp ofUnrelated(Object target, QNm field, Sequence value) {
    return new Unrelated(target, field, value);
  }

  @Override
  public boolean isUnrelated() {
    return false;
  }

  /** A class of its own, because a field would make each update larger. */
  private static final class Unrelated extends ReplaceRecordValueOp {
    Unrelated(Object target, QNm field, Sequence value) {
      super(target, field, value);
    }

    @Override
    public boolean isUnrelated() {
      return true;
    }
  }

  @Override
  public void apply() {
    target.replace(field, value);
  }

  @Override
  public Object getTarget() {
    return target;
  }

  @Override
  public java.lang.Object getTargetIdentity() {
    return new TargetFieldIdentity(target, field);
  }

  @Override
  public Sequence getContent() {
    return value;
  }

  @Override
  public void setContent(Sequence content) {
    value = content;
  }

  @Override
  public OpType getType() {
    return OpType.REPLACE_VALUE;
  }

}
