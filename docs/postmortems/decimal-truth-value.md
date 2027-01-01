# Bug: if (0.5) then 1 else 2 returned 2

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `if (0.5) then 1 else 2` and `if (xs:decimal('4294967296')) then 1 else 2` returned 2; `not(0.5)` was
  true, and `where`, `some` and `boolean()` treated these numbers as false
- Specification: XQuery 3.1 §2.4.3 rule 5: false if the number is NaN or equal to zero, otherwise true
- Trigger: an xs:decimal between -1 and 1, or one whose integer part is a multiple of 2^32
- Root cause: `Dec.booleanValue` asked whether the low 32 bits of the integer part are zero. `Int.booleanValue`
  compared with `BigDecimal.equals`, which also compares the scale.
- Why tests missed it: conditions were tested with booleans and small integers.
- Regression test: `EffectiveBooleanValueTest` (seed 20270104); 6 of 20 cases failed before the change, all pass
  after it
- Lesson: never narrow a number to ask a question about it ([Lessons](../LESSONS.md)).
