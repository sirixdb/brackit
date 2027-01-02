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
package io.brackit.query.sequence;

import io.brackit.query.atomic.Counter;
import io.brackit.query.atomic.Int32;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Item;
import io.brackit.query.jdm.Iter;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.type.Cardinality;
import io.brackit.query.jdm.type.ItemType;
import io.brackit.query.jdm.type.SequenceType;
import io.brackit.query.ErrorCode;
import io.brackit.query.QueryException;

/**
 * @author Sebastian Baechle
 */
public class TypedSequence extends AbstractSequence {

  private static final Int32 TWO = Int32.ZERO_TO_TWENTY[2];

  private final class TypedIter extends BaseIter {
    Cardinality card = type.getCardinality();
    ItemType iType = type.getItemType();
    Counter pos = new Counter();
    Iter s;
    boolean finished;

    @Override
    public Item next() {
      if (finished) {
        return null;
      }
      if (s == null) {
        s = arg.iterate();
      }

      Item item = s.next();
      if (item == null) {
        if ((pos.cmp(Int32.ZERO) == 0) && (card.moreThanZero())) {
          throw new QueryException(code, "Invalid empty typed sequence (expected %s)", card);
        }
        finished = true;
        return null;
      }

      pos.inc();
      if ((card == Cardinality.Zero) || ((pos.cmp(TWO) == 0) && (card.atMostOne()))) {
        throw new QueryException(code, "Invalid cardinality of typed sequence (expected %s): >= %s", card, pos);
      }

      if (!iType.matches(item)) {
        throw new QueryException(code, "Item of invalid type in typed sequence (expected %s): %s", iType, item);
      }

      // A singleton constraint must be checked before a consumer can stop at the first item.
      if (card.atMostOne()) {
        if (s.next() != null) {
          throw new QueryException(code, "Invalid cardinality of typed sequence (expected %s): >= 2", card);
        }
        finished = true;
      }
      return item;
    }

    @Override
    public void close() {
      if (s != null) {
        s.close();
      }
    }
  }

  final SequenceType type;
  final Sequence arg;
  /** The code of the error if an item does not have the type. */
  private final QNm code;

  public TypedSequence(SequenceType type, Sequence arg) {
    this(type, arg, ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
  }

  private TypedSequence(SequenceType type, Sequence arg, QNm code) {
    this.type = type;
    this.arg = arg;
    this.code = code;
  }

  /** The sequence without the check of its type if each sequence has this type, or this sequence. */
  public Sequence unconstrained() {
    return type.getItemType().isAnyItem() && type.getCardinality() == Cardinality.ZeroOrMany ? arg : this;
  }

  @Override
  public Iter iterate() {
    return new TypedIter();
  }

  public static Sequence toTypedSequence(SequenceType sType, Sequence s) {
    return toTypedSequence(sType, s, ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
  }

  /** @param code the code of the error if the value does not have the type */
  public static Sequence toTypedSequence(SequenceType sType, Sequence s, QNm code) {
    if (s == null) {
      if (sType.getCardinality().moreThanZero()) {
        throw new QueryException(code, "Invalid empty-sequence()");
      }
      return null;
    } else if (s instanceof Item) {
      // short-circuit wrapping of single item parameter
      ItemType itemType = sType.getItemType();

      // A single item can NEVER satisfy the Zero cardinality (empty-sequence()) — the old fast
      // path checked only itemType.matches, so `1 instance of empty-sequence()` was true.
      // (Use == Zero, NOT !moreThanZero(): moreThanZero() means "at least one REQUIRED", so it
      // is false for the ? and * cardinalities, which a single item DOES satisfy.)
      if (sType.getCardinality() == io.brackit.query.jdm.type.Cardinality.Zero) {
        throw new QueryException(code, "Single item where empty sequence expected: %s", s);
      }

      if (!itemType.matches((Item) s)) {
        throw new QueryException(code,
                                 "Item of invalid type %s in typed sequence (expected %s): %s",
                                 ((Item) s).itemType(),
                                 itemType,
                                 s);
      }

      return s;
    } else {
      // An unconstrained identity view must not hide an opted-in backend's size
      // or repeatability when a typed variable is returned through another UDF.
      if (sType.getItemType().isAnyItem() && sType.getCardinality() == Cardinality.ZeroOrMany && s.isRepeatable()) {
        return RepeatableSequence.normalize(s);
      }
      return new TypedSequence(sType, s, code);
    }
  }

  public static Item toTypedItem(SequenceType sType, Item item) {
    return toTypedItem(sType, item, ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
  }

  /** @param code the code of the error if the value does not have the type */
  public static Item toTypedItem(SequenceType sType, Item item, QNm code) {
    if (item == null) {
      if (sType.getCardinality().moreThanZero()) {
        throw new QueryException(code, "Invalid empty-sequence()");
      }
      return null;
    } else {
      // short-circuit wrapping of single item parameter
      ItemType itemType = sType.getItemType();

      // A single item can NEVER satisfy the Zero cardinality — see toTypedSequence.
      if (sType.getCardinality() == io.brackit.query.jdm.type.Cardinality.Zero) {
        throw new QueryException(code, "Single item where empty sequence expected: %s", item);
      }

      if (!itemType.matches(item)) {
        throw new QueryException(code,
                                 "Item of invalid type %s in typed sequence (expected %s): %s",
                                 item.itemType(),
                                 itemType,
                                 item);
      }

      return item;
    }
  }

  public static Item toTypedItem(SequenceType sType, Sequence s) {
    return toTypedItem(sType, s, ErrorCode.ERR_TYPE_INAPPROPRIATE_TYPE);
  }

  /** @param code the code of the error if the value does not have the type */
  public static Item toTypedItem(SequenceType sType, Sequence s, QNm code) {
    if (s == null) {
      if (sType.getCardinality().moreThanZero()) {
        throw new QueryException(code, "Invalid empty-sequence()");
      }
      return null;
    } else if (s instanceof Item item) {
      return toTypedItem(sType, item, code);
    } else {
      try (Iter it = s.iterate()) {
        Item item = it.next();
        if (it.next() != null) {
          throw new QueryException(code, "Cannot convert %s typed sequence %s to single item", sType, s);
        }
        return toTypedItem(sType, item, code);
      }
    }
  }
}
