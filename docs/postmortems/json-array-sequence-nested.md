# Bug: a sequence was inserted into an array as one nested array

- Fix / issue: the commit that adds this file
- Symptom: `append json (3,4) into [1,2]` gave `[1,2,[3,4]]`, `append json () into [1,2]` gave `[1,2,null]`, and
  `append json $d[] into $d` or a `for` expression as content ended in XPTY0004; likewise `insert json`. Of two
  insertions at the same position, the members of the second one came first.
- Specification: JSONiq Extension to XQuery, "JSON insert expression", "JSON append expression" and
  `jupd:insert-into-array($a, $i, $c)`: all items of the sequence `$c` are inserted before position `$i`, or at the
  end; insertions at the same position are merged in order
- Trigger: content that is not exactly one item, or two insertions at one position
- Root cause: both expressions evaluated their content with `evaluateToItem`, which is made for places that hold one
  item and wraps or refuses anything else.
- Why tests missed it: `InsertSequenceOrderTest` pinned the nested array as it was; the other tests inserted a
  single item, and the model test for positions compared the members that
  were inserted at one position as a set.
- Regression test: `JsonUpdateTest.everyItemOfTheContentBecomesAMember` and `updatesOfOneArrayAgreeWithTheModel`,
  which now has the order; 19 cases failed before the change, all pass after it
- Lesson: for every operand ask what zero, one and several items mean, and test all three. An invariant that a test
  relaxes because "the order is not defined" has to be looked up first ([Lessons](../LESSONS.md)).
