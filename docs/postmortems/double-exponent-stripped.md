# Bug: 1.0e10 was printed as 1.0E1

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `1.0e10` was serialized as `1.0E1`, `1.0e20` as `1.0E2`, `1.0e-10` as `1.0E-1`. Small doubles and many
  floats lost digits: `xs:float('0.00012345678')` was printed as `0.0001235`.
- Specification: F&O 3.1 §19.1.2, cast of xs:double and xs:float to xs:string
- Trigger: a double or float with an exponent that ends in zero; a value with more significant digits than the
  fixed pattern had places
- Root cause: `killTrailingZeros` assumes that a trailing zero follows a decimal point, and was called on
  scientific notation too. Independently, fixed `DecimalFormat` patterns limited the digits by their position and
  not by what is needed to read the value back.
- Why tests missed it: no test printed a number with an exponent that is a multiple of ten, and none read a
  printed number back.
- Regression test: `FloatingPointPrintTest` (seed 20270102); 15 of its 48 cases failed before the change, all pass
  after it. It prints and parses 200000 random bit patterns of each type and as many values near the limits
  between the two notations.
- Lesson: a printer needs a round-trip test ([Lessons](../LESSONS.md)).
