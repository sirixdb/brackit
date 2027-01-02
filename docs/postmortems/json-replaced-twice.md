# Bug: of two replacements of one field or position, one was dropped

- Fix / issue: the commit that adds this file
- Symptom: `(replace json value of $d.a with 5, replace json value of $d.a with 6)` gave `{"a":6}` without an error,
  for object fields and for array positions. Two stored items without a path were the same target as soon as their
  values were equal: two replacements ended in XUDY0017, and deleting one dropped the replacement of the other.
- Specification: JSONiq Extension to XQuery, chapter "Updates" (merging of update primitives): two replacing
  primitives on the same object or array with the same selector raise JNUP0009, two insertions of the same pair name
  into one object raise JNUP0005. A deletion of the same target does not change that, as in XQuery Update 1.0 §3.2.2.
- Trigger: two updates of one kind with the same target and selector in one query, also from one `for` loop
- Root cause: the check for incompatible updates knew only the target item, which for a path is the object or array
  around the value. Objects and arrays were therefore left out of the check instead of comparing the selector, too.
  For stored items it used `equals`, which compares atomic items by value.
- Why tests missed it: a test for a replacement next to a deletion existed, none for two replacements.
- Regression test: `JsonUpdateTest.twoUpdatesOfOneTargetAreRefused`, `storedItemsOfTheSameValueAreDifferentTargets`
  and `equalObjectsAndArraysOfAStoreAreOneTarget`; 11 cases failed before the change, all pass after it
- Lesson: when a check has to leave a case out to avoid false alarms, it compares the wrong thing; give every update
  an identity of target and selector and compare that ([Lessons](../LESSONS.md)).
