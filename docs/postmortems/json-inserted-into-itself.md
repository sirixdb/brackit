# Bug: a JSON value could be inserted into itself

- Fix / issue: the commit that adds this file
- Symptom: after `append json $d into $d` the array contained itself, and printing it ended in a StackOverflowError. The
  same happened with `insert json {"x": $d} into $d`, `append json $d into $d.a`, `replace json value of $d.a with $d`,
  and with two updates that are harmless on their own: `append json $a into $b, append json $b into $a`.
  `(delete json $d[0].a, append json $d[0] into $d[1])` inserted the object without the field.
- Specification: JSONiq updates: the content is copied, and all expressions of a query see the data as it was before the
  first update. An XDM instance has no cycles.
- Trigger: content that is, or contains, an object or array that the same query changes
- Root cause: the content is inserted without a copy, which is right only as long as nothing changes it.
- Repair: before the first update is applied, the content is searched for the items that the updates of the query change.
  If one is found, a copy of the content is inserted, otherwise the content itself as before. The search reads the
  content once and allocates nothing for it: for an insertion it took about 4 ns for each number and 40 ns for each
  object in the content, where a copy takes about 12 ns and 60 ns. Atomic content costs nothing.
- Left: two queries that run one after the other. The second can still change a value through the place from which the
  first one inserted it, because the first inserted no copy.
- Why tests missed it: content and target were different values in all tests.
- Regression test: `JsonInsertedContentTest`; 25 of 27 cases failed before the change, all pass after it. One test
  compares 3000 random lists of updates with the same updates in which the content is written out as text.
- Lesson: wherever a value is stored without a copy, test the value that is stored into itself
  ([Lessons](../LESSONS.md)).
