# Bug: fn:round-half-to-even failed for large precisions and ignored negative ones

- Fix / issue: the commit that adds this file
- Symptom: `fn:round-half-to-even(2.5, 2147483647)` ended in an ArithmeticException, `fn:round-half-to-even(2.5e0, -400)`
  returned NaN, `fn:round-half-to-even(25, -1)` returned 25, a precision beyond an `int` was cut to its last 32 bits, and
  `fn:round-half-to-even(1.15e0, 1)` returned 1.2
- Specification: F&O 3.1 §4.4.5: the nearest value that is a multiple of ten to the power of minus precision; 25 to the
  precision -1 is 20. An `xs:double` is rounded as its exact decimal value, and that of `1.15e0` is less than 1.15.
- Trigger: see the symptoms
- Root cause: decimals were multiplied by a power of ten whatever its size, integers were returned as they were, and
  doubles were multiplied by a power of ten, which rounds first
- Repair: a precision beyond the digits of the value is handled apart. Doubles whose product with the power of ten is
  near to the middle of two integers are rounded as decimals.
- Cost: none for integers with a precision that is not negative, and two comparisons for doubles
- Why tests missed it: the function had no test
- Regression test: `RoundHalfToEvenTest`; 25 of 41 cases failed before the change, all pass after it
- Lesson: call each function with the largest and the smallest value of each argument
  ([Lessons](../LESSONS.md)).
