# Bug: a missing field as an operand ended in a NullPointerException

- Fix / issue: the commit that adds this file
- Symptom: `typeswitch ({}.a) …`, `{ {}.a, "b": 1 }` and `jn:keys({}.a)` ended in a NullPointerException
- Specification: XQuery 3.1 §3.18.2: `empty-sequence()` matches an empty operand. JSONiq: the lookup of a missing field
  is empty, a merge of no objects is an empty object, and `keys` of no objects are no keys.
- Trigger: an operand that is empty and is not a sequence expression
- Root cause: an expression can return null for the empty sequence, and the three callers did not know
- Repair: they take null as the empty sequence
- Why tests missed it: they wrote the empty sequence as `()`, which returns a sequence object. `UdfLazyResultTest` even expected
  the NullPointerException of a function without a result; it expects the answer now.
- Regression test: `EmptyOperandTest`; 9 of 11 cases failed before the change, all pass after it
- Lesson: test empty operands in both representations, as `()` and as a missing field
  ([Lessons](../LESSONS.md)).
