# Bug: updates of stored objects took the items of names() for QNames

- Fix / issue: the commit that adds this file
- Symptom: every insertion, deletion, replacement and renaming of a field of an object of a store ended in a
  ClassCastException, and so did the insertion of a stored object into another one. `{($a, $b)}` with stored objects
  ended in an ArrayStoreException.
- Specification: JSONiq Update Facility, `jupd:insert-into-object` and the others: an update needs the names of the
  fields. `Object.names()` promises an array and nothing about its items, only `Object.name(int)` promises a QName.
- Trigger: an implementation of `Object` whose names are strings, as in SirixDB
- Root cause: three places cast the items of `names()`. All objects in memory return QNames there.
- Repair: the three places use `len()`, `name(int)` and `value(int)`
- Why tests missed it: Brackit's tests only had objects in memory
- Regression test: `StoredObjectTest` with `StoredObject`, which promises no more than the interface; 16 of 34 cases
  failed before the change, all pass after it
- Lesson: an interface that others implement needs a test double that keeps to its promises and to nothing else
  ([Lessons](../LESSONS.md)).
