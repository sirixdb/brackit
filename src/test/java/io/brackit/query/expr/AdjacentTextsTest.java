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
package io.brackit.query.expr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.management.ManagementFactory;

import com.sun.management.ThreadMXBean;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;

/**
 * XQuery 3.1 §3.9.1.3: adjacent texts are one text. The bytes that a query takes for each of them do not depend on
 * their number. A query that joins them one by one copies the first ones each time.
 */
public class AdjacentTextsTest {
  @ParameterizedTest
  @ValueSource(strings = { "<r>{for $i in 1 to %d return text {'abcdefgh'}}</r>",
      "<r>{for $i in 1 to %d return (text {'abcd'}, 'efgh')}</r>",
      "document {<r>{for $i in 1 to %d return text {'abcdefgh'}}</r>}",
      "copy $r := <r>{for $i in 1 to %d return (<c/>, 'abcdefgh')}</r> modify delete nodes $r/c return $r",
      "copy $r := <r/> modify insert nodes (for $i in 1 to %d return text {'abcdefgh'}) into $r return $r" })
  public void allocationPerTextIsConstant(String template) {
    for (int size : new int[] { 1_000, 10_000 }) {
      Query query = new Query("string-length(" + template.formatted(size) + ")");
      ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
      long before = threads.getCurrentThreadAllocatedBytes();
      StringWriter out = new StringWriter();
      query.serialize(new BrackitQueryContext(), new PrintWriter(out, true));
      long perText = (threads.getCurrentThreadAllocatedBytes() - before) / size;
      assertEquals(Integer.toString(8 * size), out.toString());
      assertTrue(perText < 3_000, size + " texts: " + perText + " bytes for each");
    }
  }
}
