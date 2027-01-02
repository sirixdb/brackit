# Bug: empty strings vanished from the content of constructed nodes

- Fix / issue: the commit that adds this file
- Symptom: `comment {"x", "", "y"}` had one blank between x and y instead of two; `text` and `processing-instruction`
  did the same, while attributes and elements were right. `text {()}` made a text node.
- Specification: XQuery 3.1 §3.9.3.4 to §3.9.3.6: each value is cast to a string, and the strings are joined with one
  blank between each pair of them. An empty string is a value. §3.9.3.4: an empty sequence makes no text node.
- Trigger: an empty string, or a node without text, in a content of more than one item
- Root cause: three copies of the code that joins the strings left out the empty ones. The fourth, for attributes and for
  `replace value of node`, was right and is now the only one.
- Why tests missed it: no test had an empty string in a sequence.
- Regression test: `NodeContentTest`; 15 of 26 cases failed before the change, all pass after it
- Lesson: one rule of the specification should be one method ([Lessons](../LESSONS.md)).
