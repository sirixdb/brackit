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
package io.brackit.query.jsonitem;

import java.util.ArrayList;
import java.util.List;

import io.brackit.query.atomic.IntNumeric;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.jdm.Sequence;
import io.brackit.query.jdm.json.Array;
import io.brackit.query.jdm.json.Object;
import io.brackit.query.jsonitem.array.DArray;
import io.brackit.query.jsonitem.object.AbstractObject;
import io.brackit.query.jsonitem.object.ArrayObject;

/**
 * Stands for an object of a store. It promises no more than {@link Object} does: the items of {@link #names()} are
 * strings and no QNames, which only {@link #name(int)} returns, it is none of the classes of objects in memory, and it
 * keeps its own copy of what is inserted.
 */
public final class StoredObject extends AbstractObject {
  private final Object fields;

  private StoredObject(Object fields) {
    this.fields = fields;
  }

  /** A copy of a value in which all objects are objects of a store. */
  public static Sequence store(Sequence value) {
    if (value instanceof Object object) {
      final QNm[] names = new QNm[object.len()];
      final Sequence[] values = new Sequence[names.length];
      for (int i = 0; i < names.length; i++) {
        names[i] = object.name(i);
        values[i] = store(object.value(i));
      }
      return new StoredObject(new ArrayObject(names, values));
    }
    if (value instanceof Array array) {
      final List<Sequence> items = new ArrayList<>();
      for (int i = 0; i < array.len(); i++) {
        items.add(store(array.at(i)));
      }
      return new DArray(items);
    }
    return value;
  }

  @Override
  public Object replace(QNm field, Sequence value) {
    fields.replace(field, store(value));
    return this;
  }

  @Override
  public Object rename(QNm field, QNm newFieldName) {
    fields.rename(field, newFieldName);
    return this;
  }

  @Override
  public Object insert(QNm field, Sequence value) {
    fields.insert(field, store(value));
    return this;
  }

  @Override
  public Object remove(QNm field) {
    fields.remove(field);
    return this;
  }

  @Override
  public Object remove(IntNumeric index) {
    return remove(index.intValue());
  }

  @Override
  public Object remove(int index) {
    fields.remove(index);
    return this;
  }

  @Override
  public Sequence get(QNm field) {
    return fields.get(field);
  }

  @Override
  public Sequence value(IntNumeric index) {
    return fields.value(index);
  }

  @Override
  public Sequence value(int index) {
    return fields.value(index);
  }

  @Override
  public Array names() {
    final List<Sequence> names = new ArrayList<>();
    for (int i = 0; i < len(); i++) {
      names.add(new Str(name(i).stringValue()));
    }
    return new DArray(names);
  }

  @Override
  public Array values() {
    return fields.values();
  }

  @Override
  public QNm name(IntNumeric index) {
    return fields.name(index);
  }

  @Override
  public QNm name(int index) {
    return fields.name(index);
  }

  @Override
  public IntNumeric length() {
    return fields.length();
  }

  @Override
  public int len() {
    return fields.len();
  }
}
