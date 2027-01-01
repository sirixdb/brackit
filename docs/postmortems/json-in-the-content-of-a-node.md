# Bug: an object, an array or a function in the content of a node ended in a ClassCastException

- Fix / issue: the commit that adds this file
- Symptom: `<e>{[1]}</e>`, `document {{}}`, `insert node {} into $x` and `<e>{function() {1}}</e>` ended in a
  ClassCastException
- Specification: the JSONiq extension to XQuery raises jerr:JNTY0011 for an object or an array in the content of a node
  and of an updating expression. XQuery 3.1 §3.9.1.3 raises XQTY0105 for a function. XQuery 3.1 takes an array apart
  there, and JSONiq does not; Brackit follows JSONiq, as it does for the string value of an array.
- Trigger: such an item in an enclosed expression
- Root cause: all items that are no nodes were cast to atomic items
- Repair: the error codes of the specifications. The cast became a test, so that the path of atomic items does the same
  work as before.
- Why tests missed it: the tests of constructors had nodes and atomic items only
- Regression test: `NodeContentTest.otherItemsAreNoContent`; 10 of 11 cases failed before the change, all pass after it
- Lesson: a cast of an item needs a proof that the query cannot give another one ([Lessons](../LESSONS.md)).
