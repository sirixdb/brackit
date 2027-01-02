# Bug: window clauses ended in an IllegalStateException

- Fix / issue: the commit that adds this file
- Symptom: a `for tumbling window` clause ended in an IllegalStateException that named a sliding window, and a
  tumbling window without an `end` condition was a syntax error
- Specification: XQuery 3.1 §3.12.4: the end condition of a tumbling window is optional, that of a sliding window is not
- Trigger: each window clause
- Root cause: Brackit has no operator for windows, and reported that with an exception that is no query error. The
  parser had exchanged the two keywords.
- Repair: the error is bit:BIDY0005, "not implemented", and names the right clause
- Left: windows are not implemented
- Why tests missed it: no test used a window
- Regression test: `WindowClauseTest`; 4 of 4 cases failed before the change, all pass after it
- Lesson: a feature that is accepted by the parser and not implemented needs a test for its error
  ([Lessons](../LESSONS.md)).
