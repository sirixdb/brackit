package io.brackit.query.update;

import io.brackit.query.BrackitQueryContext;
import io.brackit.query.Query;
import io.brackit.query.QueryContext;
import io.brackit.query.QueryException;
import io.brackit.query.atomic.QNm;
import io.brackit.query.atomic.Str;
import io.brackit.query.jdm.DocumentException;
import io.brackit.query.jdm.node.Node;
import io.brackit.query.node.d2linked.PID2Node;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** XQuery Update Facility 1.0 §2.4.3.2, Replacing the Value of a Node. */
public class ReplaceValueTest {
  /** Replaces the value of the only child of the element and returns the new value, or the error code. */
  private static String replaced(String element, String value) {
    Node<?> root = (Node<?>) new Query(element).evaluate(new BrackitQueryContext());
    String before = root.getFirstChild().getValue().stringValue();
    QueryContext ctx = new BrackitQueryContext();
    ctx.bind(new QNm("r"), root);
    ctx.bind(new QNm("v"), new Str(value));
    try {
      new Query("declare variable $r external; declare variable $v external; "
          + "replace value of node $r/node() with $v").evaluate(ctx);
    } catch (QueryException e) {
      assertEquals(before, root.getFirstChild().getValue().stringValue());
      return e.getCode().getLocalName();
    }
    return root.getFirstChild().getValue().stringValue();
  }

  /** XQDY0072: a comment contains no two adjacent hyphens and does not end with one. */
  @ParameterizedTest
  @ValueSource(strings = { "--", "a--b", "--a", "a---b", "-", "a-", "it's-" })
  public void hyphensThatEndACommentAreRefused(String value) {
    assertEquals("XQDY0072", replaced("<r><!--x--></r>", value));
  }

  @ParameterizedTest
  @ValueSource(strings = { "it's", "'", "''", "a''b", "the cats'", "-a", "a-b", "a- -b", "?>", "", " " })
  public void everyOtherCommentIsAccepted(String value) {
    assertEquals(value, replaced("<r><!--x--></r>", value));
  }

  /** XQDY0026: a processing instruction does not contain its own end. */
  @Test
  public void processingInstructionsMayNotContainTheirEnd() {
    assertEquals("XQDY0026", replaced("<r><?p x?></r>", "a?>b"));
    assertEquals("XQDY0026", replaced("<r><?p x?></r>", "?>"));
    assertEquals("a--b'?", replaced("<r><?p x?></r>", "a--b'?"));
    assertThrows(DocumentException.class, () -> new PID2Node(new QNm("p"), new Str("a?>b")));
    assertEquals("a?b>", new PID2Node(new QNm("p"), new Str("a?b>")).getValue().stringValue());
  }

  @Test
  public void textMayContainAnything() {
    assertEquals("it's -- ?>-", replaced("<r>x</r>", "it's -- ?>-"));
  }

  /** XUTY0008 and XUTY0005: a target of the wrong kind, whose message was not a valid format. */
  @Test
  public void targetsOfTheWrongKindAreRefused() {
    assertRefused("XUTY0008", "replace value of node document {<a/>} with 'x'");
    assertRefused("XUTY0005", "insert node <b/> into <!--x-->");
    assertRefused("XUTY0006", "insert node <b/> before attribute a {'x'}");
  }

  private static void assertRefused(String code, String update) {
    QueryException e = assertThrows(QueryException.class, () -> new Query(update).evaluate(new BrackitQueryContext()));
    assertEquals(code, e.getCode().getLocalName(), update);
  }
}
