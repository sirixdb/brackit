# Bug: a for clause ended the whole loop at the first empty binding

- Fix / issue: the commit that adds this file
- Symptom: `for $o in ({"b":1},{"a":2},{"b":3}) for $x in $o.b return $x` returned 1 instead of 1 and 3
- Specification: XQuery 3.1 §3.12.2: a tuple whose binding sequence is empty adds no tuple to the result; the tuples after
  it are not affected
- Trigger: a second `for` clause (or one after `let`) whose expression is the empty sequence itself, such as a field that
  an object does not have; an expression that returned an empty sequence object was not affected
- Root cause: the cursor returned null for such a tuple, which means the end of the stream
- Repair: the cursor goes on with the next input tuple
- Why tests missed it: the tests of empty bindings used expressions that return an empty sequence object
- Regression test: `ForBindEmptyTest`; 6 of 8 cases failed before the change, all pass after it
- Lesson: where the empty sequence has two representations, test both ([Lessons](../LESSONS.md)).
