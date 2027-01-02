# Bug: a key that is no string ended in a ClassCastException

- Fix / issue: the commit that adds this file
- Symptom: `{true: 1}`, `{null: 1}`, `{1: 1}` and `{<k>a</k>: 1}` ended in a ClassCastException, `{(): 1}` in a
  NullPointerException
- Specification: JSONiq Extension to XQuery, "Object construction": the key expression is atomized and cast to
  xs:string; anything that is not a single atomic value after that is a type error (XPTY0004)
- Trigger: a key expression whose value is neither an xs:string nor an xs:QName. The literals `true`, `false` and
  `null` are the easiest to meet, as they look like unquoted names.
- Root cause: after the test for a string the constructor cast whatever was left to a QName.
- Why tests missed it: all tests wrote the key as a string literal.
- Regression test: `ObjectConstructorKeyTest`; 23 of 25 cases failed before the change, all pass after it
- Lesson: a cast after a chain of type tests is an assumption about every other type; give the rest a branch of its
  own that converts it or names the error ([Lessons](../LESSONS.md)).
