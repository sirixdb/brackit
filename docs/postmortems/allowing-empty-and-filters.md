# Bug: allowing empty hid a clause from the optimizer

- Fix / issue: the commit that adds this file
- Symptom: `for $a allowing empty in (for $v in (1, 2) where $v eq 2 return $v) return $a` and
  `for $a allowing empty at $p in (1, 2) where $p eq 2 return $a` ended in bit:BIDY0001 "Could not resolve variable"
- Specification: XQuery 3.1 §3.12.2
- Trigger: `allowing empty` with a filter in the source of the clause or on its position
- Root cause: the optimizer took the marker for the position variable or the source of the clause. It did not visit the
  source, and did not know the position variable.
- Repair: it steps over the marker, and knows that the variable can be empty
- Why tests missed it: they used `allowing empty` with a list of values
- Regression test: `AllowingEmptyTest`; 6 of 8 cases failed before the change, all pass after it
- Lesson: each part of the compiler that reads the children of a node by position needs a test with all optional
  children ([Lessons](../LESSONS.md)).
