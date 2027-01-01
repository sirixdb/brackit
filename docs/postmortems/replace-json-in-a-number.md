# Bug: replace json value of D[0].n.a ended in a ClassCastException if n was a number

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `replace json value of D[0].n.a with 5` threw a ClassCastException if `n` was a number stored in a
  database. In memory it raised XUTY0008, a path into nothing raised XUDY0027, and a key that does not exist
  was passed over in silence.
- Specification: JSONiq Extension to XQuery, "JSON replace expression": JNUP0008 if the target is not a single
  object or array, JNUP0016 if the object has no such key
- Trigger: a target that is an atomic item and at the same time a `JsonItem`; a target or key that does not exist
- Root cause: the same as in [delete json](delete-json-from-a-number.md): every `JsonItem` that is no array was
  taken for an object.
- Why tests missed it: no item in this repository is a number and a `JsonItem`.
- Regression test: `JsonUpdateTest.aStoredNumberIsNoTarget`, `aTargetThatIsNoObjectOrArrayIsRefused`,
  `replaceRefusesAMissingKey` and `replaceRefusesSeveralTargets`; 13 cases failed before the change, all pass
  after it
- Lesson: see [delete json](delete-json-from-a-number.md).
