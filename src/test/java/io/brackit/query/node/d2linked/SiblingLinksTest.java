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
package io.brackit.query.node.d2linked;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.CodeTransform;
import java.lang.classfile.Opcode;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.atomic.Una;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.Stream;

/**
 * Work with one child of a node does not depend on the number of its siblings. The unit is one read of a link from a
 * child to the next or the previous one; the bytecode of the nodes is changed to count them.
 */
public class SiblingLinksTest {
  private static final QNm NAME = new QNm("c");

  /** Called by the changed bytecode. The only class of the engine that is not loaded once more. */
  public static final class Counter {
    static long reads;

    public static void read() {
      reads++;
    }
  }

  public static class Build implements IntConsumer {
    @Override
    public void accept(int size) {
      parent(size);
    }
  }

  public static class BuildByQuery implements IntConsumer {
    @Override
    public void accept(int size) {
      new Query("<r>{for $i in 1 to " + size + " return <c/>}</r>").evaluate(new BrackitQueryContext())
                                                                   .iterate()
                                                                   .next();
    }
  }

  public static class DeleteLast implements IntConsumer {
    @Override
    public void accept(int size) {
      D2Node parent = parent(size);
      D2Node last;
      while ((last = parent.getLastChild()) != null) {
        last.delete();
      }
    }
  }

  public static class MoveLastToFront implements IntConsumer {
    @Override
    public void accept(int size) {
      D2Node parent = parent(size);
      for (int i = 0; i < size; i++) {
        D2Node last = parent.getLastChild();
        parent.prepend(last);
        last.delete();
      }
    }
  }

  public static class MoveLastByQuery implements IntConsumer {
    @Override
    public void accept(int size) {
      var context = new BrackitQueryContext();
      context.bind(new QNm("r"), parent(size));
      for (int i = 0; i < 20; i++) {
        new Query("declare variable $r external; let $last := $r/*[?last()] "
            + "return (insert node $last before $last, delete node $last)").execute(context);
      }
    }
  }

  public static class InsertBeforeLast implements IntConsumer {
    @Override
    public void accept(int size) {
      D2Node last = parent(1).getLastChild();
      for (int i = 0; i < size; i++) {
        last.insertBefore(Kind.ELEMENT, NAME, null);
      }
    }
  }

  public static class ReplaceLast implements IntConsumer {
    @Override
    public void accept(int size) {
      D2Node parent = parent(size);
      for (int i = 0; i < size; i++) {
        parent.getLastChild().replaceWith(Kind.ELEMENT, NAME, null);
      }
    }
  }

  public static class WalkBackwards implements IntConsumer {
    @Override
    public void accept(int size) {
      for (D2Node node = parent(size).getLastChild(); node != null;) {
        node = node.getPreviousSibling();
      }
    }
  }

  @ParameterizedTest
  @ValueSource(classes = { Build.class, BuildByQuery.class, DeleteLast.class, MoveLastToFront.class,
      InsertBeforeLast.class, ReplaceLast.class, WalkBackwards.class })
  public void workPerChildIsConstant(Class<? extends IntConsumer> work) throws Exception {
    long small = reads(work, 1_000);
    long large = reads(work, 10_000);
    assertTrue(small <= 7 * 1_000, work.getSimpleName() + " 1,000 children: " + small);
    assertTrue(large <= 7 * 10_000, work.getSimpleName() + " 10,000 children: " + large);
  }

  /**
   * Each of the three uses of the path reads all children twice, for last() and for the selection; the updates do not.
   */
  @Test
  public void updatesOfTheLastChildAddNothingToItsPath() throws Exception {
    long large = reads(MoveLastByQuery.class, 10_000);
    assertTrue(large <= 20 * 6 * 10_100, "20 moves among 10,000 children: " + large);
  }

  private static long reads(Class<? extends IntConsumer> work, int size) throws Exception {
    Class<?> counted = new CountingLoader().loadClass(work.getName());
    IntConsumer consumer = (IntConsumer) counted.getDeclaredConstructor().newInstance();
    Counter.reads = 0;
    consumer.accept(size);
    return Counter.reads;
  }

  /** All forms of update in random order against a list: both directions, both ends and the document order agree. */
  @Test
  public void linksAgreeWithAListAfterRandomUpdates() {
    Random random = new Random(7);
    for (int run = 0; run < 200; run++) {
      D2Node parent = random.nextBoolean() ? new DocumentD2Node() : new ElementD2Node(new QNm("r"));
      List<D2Node> model = new ArrayList<>();
      for (int step = 0; step < 60; step++) {
        int at = model.isEmpty() ? 0 : random.nextInt(model.size());
        // the two ends more often than the others
        at = random.nextInt(3) == 0 ? 0 : random.nextInt(2) == 0 ? Math.max(0, model.size() - 1) : at;
        Str value = new Str("v" + run + "." + step);
        switch (model.isEmpty() ? random.nextInt(2) : random.nextInt(8)) {
          case 0 -> model.add(parent.append(Kind.COMMENT, null, value));
          case 1 -> model.addFirst(parent.prepend(Kind.COMMENT, null, value));
          case 2 -> model.add(at, model.get(at).insertBefore(Kind.COMMENT, null, value));
          case 3 -> model.add(at + 1, model.get(at).insertAfter(Kind.COMMENT, null, value));
          case 4 -> model.set(at, model.get(at).replaceWith(Kind.COMMENT, null, value));
          case 5 -> {
            D2Node deleted = model.remove(at);
            deleted.delete();
            assertDetached(deleted);
          }
          case 6 -> {
            model.get(at).deleteNextSibling();
            if (at + 1 < model.size()) {
              assertDetached(model.remove(at + 1));
            }
          }
          default -> {
            // a move is a copy to the new place and the removal of the original
            D2Node moved = model.get(at);
            model.addFirst(parent.prepend(moved));
            model.remove(moved);
            moved.delete();
          }
        }
        assertLinks(model, parent);
      }
    }
  }

  @Test
  public void mergedTextIsTheLastChild() {
    D2Node parent = new ElementD2Node(new QNm("r"));
    D2Node left = parent.append(Kind.TEXT, null, new Str("L"));
    D2Node separator = parent.append(Kind.COMMENT, null, new Str("separator"));
    parent.append(Kind.TEXT, null, new Str("R"));
    separator.delete();
    assertSame(left, left.insertAfter(Kind.TEXT, null, new Str("X")));
    assertLinks(List.of(left), parent);
    assertEquals("LXR", left.getValue().stringValue());
    D2Node next = parent.append(Kind.ELEMENT, NAME, null);
    assertLinks(List.of(left, next), parent);
  }

  @Test
  public void newContentReplacesAllChildren() {
    D2Node parent = parent(3);
    parent.setValue(new Str("text"));
    assertLinks(List.of(parent.getFirstChild()), parent);
    parent.setValue(new Str(""));
    assertLinks(List.of(), parent);
  }

  /**
   * Each path reads the nodes, so that larger ones make navigation slower: no node is larger than without the links.
   */
  @Test
  public void linksTakeNoMemory() {
    Str value = new Str("v");
    Una text = new Una("v");
    D2Node parent = new ElementD2Node(NAME);
    ElementD2Node element = (ElementD2Node) parent;
    assertEquals(48, size(() -> new ElementD2Node(element, D2Node.FIRST, NAME)));
    assertEquals(48, size(() -> new ElementD2Node(NAME)));
    assertEquals(32, size(() -> new TextD2Node(element, D2Node.FIRST, text)));
    assertEquals(32, size(() -> new CommentD2Node(element, D2Node.FIRST, value)));
    assertEquals(40, size(() -> new PID2Node(element, D2Node.FIRST, NAME, value)));
    assertEquals(40, size(() -> new AttributeD2Node(element, D2Node.FIRST, NAME, text)));
  }

  private static Object sink;

  private static long size(Supplier<D2Node> constructor) {
    var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    long least = Long.MAX_VALUE;
    for (int i = 0; i < 20; i++) {
      long before = threads.getCurrentThreadAllocatedBytes();
      for (int j = 0; j < 1_000; j++) {
        sink = constructor.get();
      }
      least = Math.min(least, threads.getCurrentThreadAllocatedBytes() - before);
    }
    return least / 1_000;
  }

  /** A root without children keeps its number where a child keeps its position. */
  @Test
  public void rootsAreInTheOrderOfTheirCreation() {
    List<D2Node> roots = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      roots.add(new ElementD2Node(NAME));
      roots.add(new TextD2Node(new Str("t")));
      roots.add(new AttributeD2Node(NAME, new Str("a")));
      roots.add(new CommentD2Node(new Str("c")));
      roots.add(new PID2Node(NAME, new Str("p")));
      roots.add(new DocumentD2Node((String) null));
    }
    D2Node parent = parent(1);
    for (Kind kind : List.of(Kind.COMMENT, Kind.ELEMENT, Kind.TEXT)) {
      D2Node child = parent.append(kind, NAME, new Str("x"));
      child.delete();
      roots.add(child);
    }
    for (int i = 0; i < roots.size(); i++) {
      for (int j = 0; j < roots.size(); j++) {
        assertEquals(Integer.signum(i - j), Integer.signum(roots.get(i).cmp(roots.get(j))), i + " " + j);
      }
    }
  }

  private static void assertDetached(D2Node node) {
    assertNull(node.getParent());
    assertNull(node.getNextSibling());
    assertNull(node.getPreviousSibling());
    assertNull(node.sibling);
    assertNull(node.previous);
  }

  private static void assertLinks(List<D2Node> model, D2Node parent) {
    List<D2Node> forward = new ArrayList<>();
    try (Stream<? extends D2Node> children = parent.getChildren()) {
      D2Node child;
      while ((child = children.next()) != null) {
        forward.add(child);
      }
    }
    assertEquals(model, forward);
    List<D2Node> backward = new ArrayList<>();
    for (D2Node child = parent.getLastChild(); child != null; child = child.getPreviousSibling()) {
      backward.addFirst(child);
    }
    assertEquals(model, backward);
    for (int i = 1; i < model.size(); i++) {
      assertTrue(model.get(i - 1).cmp(model.get(i)) < 0);
    }
  }

  private static D2Node parent(int size) {
    D2Node parent = new ElementD2Node(new QNm("r"));
    for (int i = 0; i < size; i++) {
      parent.append(Kind.ELEMENT, NAME, null);
    }
    return parent;
  }

  /** Loads the engine once more and calls {@link Counter#read()} before each read of a link. */
  private static final class CountingLoader extends ClassLoader {
    private static final ClassDesc COUNTER = ClassDesc.of(Counter.class.getName());

    CountingLoader() {
      super(SiblingLinksTest.class.getClassLoader());
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
      if (!name.startsWith("io.brackit.query.") || name.equals(Counter.class.getName())) {
        return super.loadClass(name, resolve);
      }
      synchronized (getClassLoadingLock(name)) {
        Class<?> loaded = findLoadedClass(name);
        return loaded != null ? loaded : findClass(name);
      }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
      try (var in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
        if (in == null) {
          throw new ClassNotFoundException(name);
        }
        byte[] code = in.readAllBytes();
        if (name.startsWith(SiblingLinksTest.class.getPackageName())) {
          ClassFile file = ClassFile.of();
          code = file.transformClass(file.parse(code), ClassTransform.transformingMethodBodies(countLinkReads()));
        }
        return defineClass(name, code, 0, code.length);
      } catch (IOException e) {
        throw new ClassNotFoundException(name, e);
      }
    }

    private static CodeTransform countLinkReads() {
      return (code, element) -> {
        if (element instanceof FieldInstruction field && field.opcode() == Opcode.GETFIELD && (field.name()
                                                                                                    .equalsString("sibling")
            || field.name().equalsString("previous"))) {
          code.invokestatic(COUNTER, "read", MethodTypeDesc.ofDescriptor("()V"));
        }
        code.with(element);
      };
    }
  }
}
