# Bug: delete json D[0].n.a ended in a ClassCastException if n was a number

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `delete json D[0].n.a` threw a ClassCastException if `n` was a number stored in a database. With an
  in-memory number the same query raised XUTY0007. `delete json $d.b` without a key `b` and a path into nothing,
  `$d[3].a`, changed nothing without a word.
- Specification: JSONiq Extension to XQuery, "JSON delete expression": JNUP0008 if the target is not a single
  object or array, JNUP0016 if the object has no such key
- Trigger: a target that is an atomic item and at the same time a `JsonItem`, as the stored numbers of SirixDB are;
  a target or key that does not exist
- Root cause: `DeleteJson` asked whether the item is a `JsonItem` and concluded that one that is no array is an
  object. Nothing looked for a missing target or key.
- Why tests missed it: no item in this repository is a number and a `JsonItem`, so the cast could not fail here.
- Regression test: `JsonUpdateTest.aStoredNumberIsNoTarget` (a number that is a `JsonItem`),
  `aTargetThatIsNoObjectOrArrayIsRefused` and `aMissingKeyIsRefused`; 15 cases failed before the change, all pass
  after it.
- Choice: the specification allows one target. Brackit deletes from every item of a sequence, `$d[].a`; that stays,
  and each item has to satisfy the rules, otherwise nothing is deleted.
- Lesson: ask for the type that is needed, not for one that usually implies it ([Lessons](../LESSONS.md)).
