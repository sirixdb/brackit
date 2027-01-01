# Bug: a JSON key could not be taken away and given again in one query

- Fix / issue: the commit that adds this file
- Symptom: `(delete json $d.a, insert json {"a":3} into $d)` ended in JNUP0006, "the object already has a key 'a'".
  The same held for `rename json $d.a as "b"` together with a deletion or renaming of `b`.
- Specification: JSONiq Extension to XQuery, chapter "Updates" (application of pending updates): selectors refer to
  the data as it was before the first update, the order in which the updates are applied does not affect the result,
  and JNUP0006 is raised if an object has two fields of the same name *after* all updates.
- Trigger: a key that one update removes and another one of the same query inserts or uses as a new name
- Root cause: a new key was compared with the object as it was before the updates, at the moment the expression was
  evaluated. Without that check the fixed order of the kinds of updates (insert, replace, rename, delete) would have
  deleted the new field as well.
- Why tests missed it: the tests pinned the early error; no test combined a deletion with an insertion of its key.
- Regression test: `JsonUpdateTest.aKeyThatIsTakenAwayIsFreeInTheSameQuery`, `updatesOfOneObjectAgreeWithTheModel`
  (2000 random sets of updates in random order) and `twoFieldsOfOneNameAfterAllUpdatesAreRefused`; 18 cases failed
  before the change, all pass after it
- Choice: a new field comes after the fields that stay, and a renamed field keeps its place. JSONiq gives the fields
  of an object no order. Two exchanged names need a name that is free in between: the old one with an apostrophe.
- Lesson: pending updates have to be judged by their common result, so check them where all of them are known, not
  one by one where they arise ([Lessons](../LESSONS.md)).
