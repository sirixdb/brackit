# Bug: insert json, append json and rename json ended in internal exceptions

- Fix / issue: the commit that adds this file; found while repairing `delete json` and `replace json value of`
- Symptom: `insert json 5 into $object`, `insert json () into $object`, `insert json 5 into $a at position $i`,
  `rename json $d.a as 5` and `rename json $d as "b"` ended in a ClassCastException, NullPointerException or
  IllegalArgumentException. `insert json {"x":1,"a":2} into {"a":1}` inserted `x` and then failed. Renaming a field
  to the name of another one produced an object with two fields of that name.
- Specification: JSONiq Extension to XQuery, "JSON insert, append and rename expression": JNUP0008 for a target that
  is not a single object or array, JNUP0007 for a position or name of the wrong type, JNUP0016 for a key or position
  that does not exist, JNUP0006 for two fields of the same name, JNUP0019 for content that is not an object
- Trigger: any target, position, name or content of another type than the expression expects
- Root cause: each expression had its own unchecked casts; the position of an insertion was cast by the compiler
  and had to be a literal, and -1 stood for "no position". Name collisions were found field by field while the
  update was being applied.
- Why tests missed it: the tests ran one well-formed update of each kind and did not look at the result.
- Regression test: `JsonUpdateTest.insertAppendAndRenameRefuseAWrongTarget` and
  `insertAppendAndRenameChangeTheirTarget`; 35 cases failed before the change, all pass after it
- Lesson: see [delete json](delete-json-without-selector.md); decide that an update is possible before it
  becomes pending ([Lessons](../LESSONS.md)).
