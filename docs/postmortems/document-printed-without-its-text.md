# Bug: a document was printed as its first element only

- Fix / issue: the commit that adds this file
- Symptom: `document {"x"}` ended in a NullPointerException, and the comments, processing instructions and texts next to
  the root element were silently missing in the output
- Specification: XSLT and XQuery Serialization 3.1 §2: a document node is replaced by its children.
- Trigger: printing a document node that has no element, or anything next to it
- Root cause: four copies of the same loop looked for the first element among the children. Only one of them expected a
  document without children, and none a document without an element.
- Repair: one method prints all children; the four places use it.
- Why tests missed it: all documents in the tests consist of one element.
- Regression test: `StringSerializerTest.allChildrenOfADocument`; 8 of 9 cases failed before the change, all pass
  after it
- Lesson: print every node that a constructor can make, and read it back ([Lessons](../LESSONS.md)).
