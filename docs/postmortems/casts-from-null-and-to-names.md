# Bug: comparisons and casts with null or a QName ended in internal errors

- Fix / issue: the commit that adds this file
- Symptom: `xs:int(null)` and `<a/> = null` raised bit:BIDY0001 "Unexpected primitive target type",
  `<a>x</a> = xs:QName("x")` ended in a NullPointerException, and `xs:QName(1)` returned a name that is no name
- Specification: F&O 3.1 §19.1: only strings and untyped values can be cast to `xs:QName`. XQuery 3.1 §3.7.2: an
  untyped value is cast to the type of the other operand. JSONiq: null is less than each other value and equal to
  itself only.
- Trigger: see the symptoms
- Root cause: derived types of null were cast through the type of null, and the cast to `xs:QName` had no types that it
  rejected and needs the namespaces of the expression, which a comparison does not have
- Repair: null is compared with an untyped value as with a string. The other casts raise err:XPTY0004.
- Choice: an untyped value compared with an `xs:QName` is a type error too. The specification casts it; without the
  namespaces of the expression, a prefix would be lost or the comparison would be wrong without a sign.
- Why tests missed it: casts were tested for the pairs of types that the table allows
- Regression test: `CastOfNullAndNamesTest`; 16 of 26 cases failed before the change, all pass after it
- Lesson: test each row of the casting table also with the types that it excludes ([Lessons](../LESSONS.md)).
