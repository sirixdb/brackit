# Bug: updates of parsed JSON objects were lost

- Fix / issue: the commit that adds this file
- Symptom: `insert json {"b": 2} into $d` and `delete json $d.a` did nothing and raised no error
- Specification: JSONiq updates: the field is in the object, or no longer in it, after the query
- Trigger: an object of the class `CompactObject`. The fast JSON parser makes them (the elements of a streamed document,
  the input of BrackitJq, sorted rows that are read back from disk), and so does the vectorized grouping.
- Root cause: `CompactObject.insert` and `remove` returned a changed copy, while the updates, like every other caller,
  expect the object itself to change.
- Why tests missed it: the tests of the updates use objects written in the query, which are of another class.
- Regression test: `JsonInsertedContentTest.updatesOfParsedObjects`; 6 of 7 cases failed before the change, all pass
  after it
- Lesson: run the tests of an interface against each class that implements it ([Lessons](../LESSONS.md)).
