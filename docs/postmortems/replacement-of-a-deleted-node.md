# Bug: deleting a node also dropped its replacement

- Fix / issue: the commit that adds this file
- Symptom: `(replace node $e/x with <z/>, delete node $e/x)` removed x and did not insert z
- Specification: XQuery Update 1.0 §3.2.2: replaceNode is applied before delete. The replaced node has no parent any
  more, so that delete does nothing, and the replacement stays.
- Trigger: one query that replaces and deletes the same node
- Root cause: the replacement was taken for a change of the node itself, like a new name or value, which is skipped if the
  node is deleted.
- Why tests missed it: the tests that skip updates of deleted nodes use new values only.
- Regression test: `ReplaceDeletedNodeTest`; 7 of 11 cases failed before the change, all pass after it
- Lesson: an update may be skipped only if nobody can see its result ([Lessons](../LESSONS.md)).
