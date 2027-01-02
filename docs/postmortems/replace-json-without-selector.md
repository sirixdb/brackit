# Bug: replace json value of $d[1].t[] ended in a NullPointerException

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `replace json value of $d[1].t[] with 5` threw a NullPointerException. A computed key,
  `$d.(concat("a", "b"))`, threw a ClassCastException, as did a target that is a sequence of exactly one object,
  `$d[].a`.
- Specification: JSONiq Extension to XQuery, "JSON replace expression": JNUP0007 if the selector is not a single
  position (array) or key (object), JNUP0016 if the array has no such position
- Trigger: a selector that is absent, empty or of the wrong kind; a key that is not written as a name; a lazy
  sequence of one item as the target
- Root cause: `ReplaceJsonValue` cast the evaluated selector, and went on with the sequence after it had already
  taken the single item out of it.
- Why tests missed it: the tests replaced one value by a written name and one by a written position.
- Regression test: `JsonUpdateTest.aSelectorOfTheWrongKindIsRefused`, `aPositionOutOfRangeIsRefused` and
  `replaceChangesWhatItsPathReads`; 18 of 30 cases failed before the change, all pass after it
- Lesson: see [delete json](delete-json-without-selector.md); the rule now has one place, `JsonUpdateRules`.
