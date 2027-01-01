# Bug: delete json $d[1].t[] ended in a NullPointerException

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `delete json $d[1].t[]` threw a NullPointerException. `delete json $d["1"]`, `$d[1.0]` and `$d.a` on an
  array threw a ClassCastException, and `delete json $d[0]` or `$d[]` on an object did nothing without a word.
- Specification: JSONiq Extension to XQuery, "JSON delete expression": JNUP0007 if the selector is not a single
  position (array) or key (object), JNUP0016 if the array has no such position
- Trigger: a selector that is absent, empty, or of the kind that belongs to the other container
- Root cause: `DeleteJson` cast the evaluated selector to `Int32` for an array without looking at it, and ignored
  every selector for an object that was neither a name nor a string.
- Why tests missed it: the tests of the update expressions ran one well-formed update each and did not look at the
  data afterwards.
- Regression test: `JsonUpdateTest.deleteRefusesASelectorOfTheWrongKind`, `deleteRefusesAPositionOutOfRange` and
  `deleteRemovesWhatItsPathReads`; 16 of 22 cases failed before the change, all pass after it.
- Choice: the specification casts the selector to xs:integer or xs:string. Brackit's lookup does not cast `1.5` or
  `"1"` to a position and reads an integer after a dot as the position of a field. An update that did cast would
  change an entry that the same path does not read, so these selectors raise JNUP0007.
- Lesson: an update expression needs tests for every kind of wrong target that compare the data before and after
  ([Lessons](../LESSONS.md)).
