# Bug: the error of an incomplete query had no message

- Fix / issue: the commit that adds this file
- Symptom: `(1+)` raised "err:XPST0003: null", and `if (` raised "err:XPST0003: Index 4 out of bounds for length 4"
- Specification: XQuery 3.1 §2.3.1 and appendix F: err:XPST0003 for a query that is not in the grammar; the text is
  left to the implementation
- Trigger: an operand, a name or a type is missing
- Root cause: the parser adds what it found to the tree, and the message was that of the exception for null
- Repair: the message says that an expression, a name or a type is expected, and where
- Why tests missed it: they compared the codes of errors
- Regression test: `IncompleteQueryTest`; 14 of 15 cases failed before the change, all pass after it
- Lesson: cut queries off at each place and read the messages ([Lessons](../LESSONS.md)).
