# Bug: constructed elements contained empty text nodes

- Fix / issue: the commit that adds this file
- Symptom: `count(<a>{""}</a>/node())` was 1, `deep-equal(<a>{""}</a>, <a/>)` was false, and
  `<a>{"", attribute b {1}}</a>` was refused with XQTY0024
- Specification: XQuery 3.1 §3.9.1.3: adjacent atomic values are one text node, adjacent text nodes are merged, and
  after that a text node of length zero is deleted. The attribute rule holds for what is left. Documents: §3.9.3.3.
- Trigger: an empty string, an untyped value or a text node without characters as content of an element or a document
- Root cause: each value became a node at once and was never looked at again.
- Repair: the values between two nodes are collected first. They become one node, or none if there are no characters.
  A blank that stands between two empty values is kept: `<a>{"x", "", "y"}</a>` still has two.
- Cost: no more allocation. An element with one value takes 552 instructions instead of 559, with three values 2172
  instead of 2687 and 544 bytes instead of 608, and with two element children 1364 instead of 1344.
- Why tests missed it: an empty text node is invisible in the output; no test counted nodes.
- Regression test: `NodeContentTest`, which also compares random content with the rules of the specification; 13 of the
  20 new cases failed before the change, all pass after it
- Lesson: count and compare the nodes of constructed trees, not only their text ([Lessons](../LESSONS.md)).
