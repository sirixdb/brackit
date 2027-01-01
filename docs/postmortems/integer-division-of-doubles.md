# Bug: integer division of doubles rounded down and returned infinity

- Fix / issue: the commit that adds this file
- Symptom: `-7 idiv 2e0` returned -4, `-4e9 idiv 1` returned -2147483648, `9223372036854775807e0 idiv 1` returned
  9223372036854776000, `7 idiv 0e0` returned INF, and `xs:double('NaN') idiv 1` ended in a NumberFormatException
- Specification: F&O 3.1 §4.2.5 (`op:numeric-integer-divide`): the quotient is truncated toward zero. A divisor of zero
  is err:FOAR0001, and a dividend that is infinite, an operand that is NaN, or an overflow is err:FOAR0002.
- Trigger: an operand of type `xs:double` or `xs:float`
- Root cause: the quotient was rounded with `floor`, only its upper bound was checked before it became an `int`, and a
  large one was converted through its shortest decimal text
- Repair: the quotient is truncated and converted exactly; a quotient that is no number raises the error
- Cost: none for quotients in the range of an `int`: one comparison instead of the calls of `floor` and the checks for
  zero and infinity
- Why tests missed it: they divided positive numbers
- Regression test: `IntegerDivisionTest`; 22 of 27 cases failed before the change, all pass after it
- Lesson: test a conversion with both signs and with values beyond each integer type
  ([Lessons](../LESSONS.md)).
