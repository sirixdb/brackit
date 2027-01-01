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
package io.brackit.query.update;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.atomic.QNm;
import io.brackit.query.jdm.Kind;
import io.brackit.query.jdm.node.Node;
import io.brackit.query.update.op.DeleteOp;
import io.brackit.query.update.op.ReplaceNodeOp;

/** XQuery Update 1.0 §3.2.2: a node is replaced before nodes are deleted, so that its replacement stays. */
public class ReplaceDeletedNodeTest {
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = { "delete node $d/x, replace node $d/x with <z/> | t z c y",
      "replace node $d/x with (<z/>, 'u'), delete node $d/x | t z u c y",
      "delete node $d/x, replace node $d/x with () | t c y",
      "delete node $d/x, replace node $d/x with <z/>, rename node $d/x as 'k' | t z c y",
      "delete node $d/text(), replace node $d/text() with 'u' | u x c y",
      "delete node $d/text(), replace value of node $d/text() with 'u' | x c y",
      "delete node $d/text(), replace node $d/text() with (), delete node $d/x | c y",
      "delete node $d/comment(), replace node $d/comment() with <z/> | t x z y",
      "delete node $d/x, insert node <b/> before $d/x, insert node <a/> after $d/x, replace node $d/x with <z/> | t b z a c y",
      "delete node $d/y, replace node $d/x with <z/> | t z c" })
  public void theReplacementStays(String updates, String expected) {
    StringWriter out = new StringWriter();
    new Query("copy $d := <e>t<x/><!--c--><y/></e> modify (" + updates
        + ") return string-join(for $n in $d/node() return if ($n instance of element()) then name($n) else string($n), ' ')").serialize(new BrackitQueryContext(),
                                                                                                                                         new PrintWriter(out,
                                                                                                                                                         true));
    assertEquals(expected, out.toString(), updates);
  }

  /** A store is not asked to delete a node that it has replaced. */
  @Test
  public void aReplacedNodeIsNotDeletedAgain() {
    List<String> applied = new ArrayList<>();
    Node<?> root = new BrackitQueryContext().getNodeFactory().element(new QNm("e"));
    Node<?> first = root.append(Kind.ELEMENT, new QNm("x"), null);
    Node<?> second = root.append(Kind.ELEMENT, new QNm("y"), null);
    UpdateList updates = new UpdateList();
    for (Node<?> node : List.of(first, second)) {
      updates.append(new DeleteOp(node) {
        @Override
        public void apply() {
          applied.add(node.getName().toString());
          super.apply();
        }
      });
    }
    updates.append(new ReplaceNodeOp(first));
    updates.apply();
    assertEquals(List.of("y"), applied);
    assertEquals(null, root.getFirstChild());
  }
}
