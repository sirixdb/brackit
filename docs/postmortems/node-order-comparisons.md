# Bug: << and >> were false for ancestors and attributes

- Fix / issue: the commit that adds this file
- Symptom: `let $r := <r><a/></r> return $r << $r/a` returned false instead of true; comparisons with an attribute
  were always false
- Specification: XQuery 3.1 §3.5.3: `<<` is true if the first node stands before the second in document order; XDM 3.1
  §2.4: an element stands before its attributes, and these before its children
- Trigger: one operand is an ancestor of the other, or an attribute
- Root cause: the operators asked whether one node is on the preceding or following axis of the other. These axes
  leave out ancestors, descendants and attributes
- Repair: the operators use the comparison that also sorts path results. It replaces one call by one call and no
  longer walks up to the root a second time
- Why tests missed it: no test used `<<` or `>>`
- Regression test: `AxesTest.nodeComparisonsFollowDocumentOrder` compares every pair of nodes of 60 generated trees
  with the order of a full walk, `nodesOfDifferentTreesHaveOneOrder` two trees; both failed before the change and pass
  after it. `documentOrderHoldsAfterUpdates` does the same after random inserts and deletes and passed before, too
- Lesson: an axis is not an order ([Lessons](../LESSONS.md)).
