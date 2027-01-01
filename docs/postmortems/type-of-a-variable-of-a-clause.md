# Bug: a type at a variable of a clause was unknown

- Fix / issue: the commit that adds this file
- Symptom: `let $a as xs:integer := 1 return $a` raised err:XPST0008 "Unknown type: 'xs:integer'", and so did `for` and
  `some … satisfies` with an atomic type. Types such as `item()` and `node()` worked.
- Specification: XQuery 3.1 §3.12.1: the variable of a clause can have a type declaration; err:XPTY0004 if the value
  does not match
- Trigger: an atomic type at the variable of a `for`, `let` or quantified expression
- Root cause: the analyzer did not resolve the prefix of the type, and the translator looked for a type without a
  namespace
- Repair: the analyzer resolves it as at the other places
- Why tests missed it: the tests of types at clauses used `item()`
- Regression test: `TypedVariableTest`; 12 of 12 cases failed before the change, all pass after it
- Lesson: test a part of the grammar that occurs at several places at each of them ([Lessons](../LESSONS.md)).
