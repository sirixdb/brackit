# Bug: instance of took an error of its operand for an answer

- Fix / issue: the commit that adds this file
- Symptom: `(1, 'a' + 1) instance of xs:integer*` was false, and `(1 + 'a') treat as xs:integer` raised err:XPDY0050
- Specification: XQuery 3.1 §2.3.4 and §3.18: an error of an operand is the error of the expression; err:XPDY0050 is for
  a value of another type
- Trigger: an operand that raises err:XPTY0004 itself
- Root cause: both expressions checked the type with a method that raises err:XPTY0004, and caught this code around the
  evaluation of the operand
- Repair: `instance of` asks whether the value has the type, without an exception. `treat as` gives the check the code
  for its error.
- Why tests missed it: their operands had no errors
- Regression test: `TypeErrorsOfOperandsTest`; 7 of 34 cases failed before the change, all pass after it
- Lesson: do not use an error code that an operand can raise as the signal of a check. Test each operator with an
  operand that fails ([Lessons](../LESSONS.md)).
