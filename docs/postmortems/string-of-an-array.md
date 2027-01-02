# Bug: fn:string of an object or array ended in a ClassCastException

- Fix / issue: the commit that adds this file
- Symptom: `string([1])` and `string({"a": 1})` ended in a ClassCastException, and so did the string of a function
- Specification: JSONiq extension to XQuery, error codes: JNTY0024, the string value of an object or array is requested.
  F&O 3.1 §2.3: FOTY0014 for a function item. F&O gives FOTY0014 to its own maps and arrays, too; Brackit's objects and
  arrays are the ones of JSONiq, whose code is taken, as for the updates.
- Trigger: `fn:string` with an item that is neither atomic nor a node
- Root cause: what was not atomic was taken for a node. All other functions atomize the argument, which refuses it.
- Why tests missed it: the tests called the function with atomic items and nodes.
- Regression test: `StringValueTest`; 8 of 15 cases failed before the change, all pass after it. One case calls every
  function of F&O with an object and an array in each argument.
- Lesson: call every function with every kind of item ([Lessons](../LESSONS.md)).
