# Bug: two fields of one object could not be renamed in one query

- Fix / issue: the commit that adds this file
- Symptom: `(rename json $d.a as "c", rename json $d.b as "d")` ended in XUDY0015, "target of more than one replace
  operation". `(rename json $d.a as "c", delete json $d.a)` kept the value of `a` under the name `c`: the deletion
  was lost.
- Specification: JSONiq Extension to XQuery, chapter "Updates" (merging of update primitives): only two renamings of
  the same object with the same selector are an error, JNUP0010; a renaming is omitted if the same pair is deleted.
  XUDY0015 (XQuery Update 1.0 §2.4.4) is about XML nodes.
- Trigger: a renaming of a field and any other renaming in the same object, or the deletion of that field
- Root cause: `RenameRecordFieldOp` was the one update with a path that had no identity of target and selector, so
  that the object itself was its target for both checks.
- Why tests missed it: the tests combined replacements and deletions, never two renamings.
- Regression test: `JsonUpdateTest.updatesOfDifferentTargetsAreAllApplied` and `twoUpdatesOfOneTargetAreRefused`;
  4 cases failed before the change, all pass after it
- Lesson: see [the replacement that was dropped](json-replaced-twice.md); a default that is right for one kind of
  target is a fault for the other, so test every pair of update kinds ([Lessons](../LESSONS.md)).
