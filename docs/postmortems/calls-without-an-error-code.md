# Bug: calls of items that are no functions failed without a code

- Fix / issue: the commit that adds this file
- Symptom: `1(2)`, `()(1)`, `[1, 2](1, 2)` and `{"a": 1}("a", "b")` raised an error without a code and a message,
  `[1, 2](())` ended in a NullPointerException, and `[1, 2](4294967296)` returned the first entry
- Specification: XQuery 3.1 §3.2.2: err:XPTY0004 if the value is not a single function item or the number of arguments
  differs from its arity
- Trigger: see the symptoms
- Root cause: the errors were left as a placeholder, and the position was cut to 32 bits
- Repair: the errors have the code and name the item. A position beyond an `int` is out of the bounds of each array.
- Cost: two comparisons for each call of an array
- Why tests missed it: they called arrays and objects with one valid argument
- Regression test: `DynamicCallTest`; 10 of 19 cases failed before the change, all pass after it
- Lesson: search for errors with an empty code ([Lessons](../LESSONS.md)).
