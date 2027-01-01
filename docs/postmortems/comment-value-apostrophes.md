# Bug: replacing the value of a comment looked for apostrophes instead of hyphens

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `replace value of node $r/comment() with "a''b"` was refused with XQDY0072, a value with `--` was not.
  The node implementation of Brackit refused it later, while the updates were being applied, with bit:BIDY0200;
  a store without that check would have kept a comment that cannot be serialized.
- Specification: XQuery Update Facility 1.0 §2.4.3.2, which refers to the rules of computed comment constructors,
  XQuery 3.1 §3.9.3.6: XQDY0072 if the content contains two adjacent hyphens or ends with a hyphen
- Trigger: a new comment value with `''`, a final `'`, `--` or a final `-`
- Root cause: the two hyphens of the specification were typed as two apostrophes. In the same way
  `PID2Node` looked for `?>-` instead of `?>`, and two error messages had a format that `String.format` rejects, so
  that a target of the wrong kind ended in an UnknownFormatConversionException.
- Why tests missed it: no test replaced the value of a comment, and no test reached the two messages.
- Regression test: `ReplaceValueTest`; 13 of 21 cases failed before the change, all pass after it
- Lesson: test a rule about characters with the characters of the rule ([Lessons](../LESSONS.md)).
