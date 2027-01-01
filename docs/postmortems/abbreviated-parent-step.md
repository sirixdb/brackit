# Bug: the step .. did not find the document node

- Fix / issue: the commit that adds this file
- Symptom: `count(document {<a/>}/a/..)` returned 0 instead of 1
- Specification: XQuery 3.1 §3.3.5: `..` is short for `parent::node()`
- Trigger: `..` from a child of a document node
- Root cause: the parser made `parent::*` of it, which finds elements only
- Repair: it makes `parent::node()` of it
- Why tests missed it: the tests went from elements to elements
- Regression test: `AxesTest.theAbbreviatedParentStepFindsEveryKindOfParent` goes from every node of 60 generated
  trees; it failed before the change and passes after it
- Lesson: test an abbreviation against its long form for every kind of node ([Lessons](../LESSONS.md)).
