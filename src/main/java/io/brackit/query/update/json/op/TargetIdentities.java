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

import io.brackit.query.atomic.Atomic;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.array.DRArray;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jdm.json.UpdatableJsonItem;

/**
 * Shared identity objects for JSON update operations.
 * <p>
 * These identities are used by {@code UpdateList.apply()} to skip "property updates"
 * (e.g., {@code REPLACE_VALUE}) when the same target is marked for {@code DELETE}.
 * <p>
 * Important: These must be shared types (not private inner classes) so that
 * {@code Set.contains()} can match identities across different operation classes.
 * <p>
 * In-memory arrays and range views use backing-list identity and absolute snapshot positions.
 * Other arrays and objects use {@code equals}: a store may hand out a new instance for the same node on each access.
 */
record TargetIndexIdentity(java.lang.Object target, int index) {
  TargetIndexIdentity(Array target, int index) {
    this(TargetArrayIdentity.of(target), TargetArrayIdentity.position(target, index));
  }
}

record TargetArrayIdentity(java.lang.Object values) {
  static java.lang.Object of(Array target) {
    if (target instanceof DArray array) {
      return new TargetArrayIdentity(array.values());
    }
    if (target instanceof DRArray slice) {
      return new TargetArrayIdentity(slice.sharedValues());
    }
    return target;
  }

  static int position(Array target, int index) {
    return target instanceof DRArray slice ? slice.startIndex() + index : index;
  }

  @Override
  public boolean equals(java.lang.Object other) {
    return other instanceof TargetArrayIdentity that && values == that.values;
  }

  @Override
  public int hashCode() {
    return System.identityHashCode(values);
  }
}

record TargetFieldIdentity(Object target, QNm field) {
}

/** An item of a store without a path to it. Atomic items are equal by their value, which does not tell them apart. */
record TargetItemIdentity(UpdatableJsonItem target) {
  @Override
  public boolean equals(java.lang.Object o) {
    return o instanceof TargetItemIdentity that && (target == that.target || !(target instanceof Atomic) && target
                                                                                                                  .equals(that.target));
  }
}
