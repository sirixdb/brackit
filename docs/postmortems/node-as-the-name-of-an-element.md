# Bug: a constructed node could not be the name of an element

- Fix / issue: the commit that adds this file
- Symptom: `element {<a>b</a>} {0}` and `element {text {"x"}} {0}` ended in bit:BIDY0001 "Could not resolve variable
  fs:parent", inside of another element in XPTY0004
- Specification: XQuery 3.1 §3.9.3.1: the name expression is atomized, and a node has a typed value
- Trigger: a constructor that is the whole name expression of a computed element
- Root cause: the translator took each constructor below a computed element for its content, which is appended to the
  element right away
- Repair: only constructors in the content are appended
- Why tests missed it: computed names were strings and QNames in all tests
- Regression test: `ComputedNameTest.aNodeIsTheName`; 9 of 11 cases failed before the change, all pass after it
- Lesson: a rule about the children of a node of the syntax tree has to name the child that it means
  ([Lessons](../LESSONS.md)).
