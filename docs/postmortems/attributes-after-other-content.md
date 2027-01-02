# Bug: attributes as content were not checked

- Fix / issue: the commit that adds this file
- Symptom: `<a>x{attribute b {1}}</a>` gave `<a b="1">x</a>`. Two attributes of one name, and an attribute in a
  document, were refused with the error of the store, `bit:BIDY0200`. `<a b="1" b="2"/>` was accepted in a branch that
  did not run. An update reported the code of a constructor.
- Specification: XQuery 3.1 §3.9.1.3 and §3.9.3.1: XQTY0024 for an attribute after other content and XQDY0025 for two
  of one name; §3.9.1.1: XQST0040 for two in a direct constructor, XQST0022 for an expression in a namespace
  declaration; §3.9.3.3: XPTY0004 in a document. XQuery Update 3.0 §3.1.1 and §3.1.3: XUTY0004.
- Trigger: an attribute constructor in curly braces after text or an element
- Root cause: each pair of curly braces was checked for itself, so that what came before it was not known. The other
  rules had no check at all.
- Repair: the element is asked whether it has children when an attribute arrives. Nothing is checked for an attribute
  that is written in the start tag, except once when the query is compiled.
- Why tests missed it: the tests had one expression with attribute and text, never two.
- Regression test: `AttributeContentTest`; 22 of 32 cases failed before the change, all pass after it
- Lesson: a rule about the content of a node has to see the whole content ([Lessons](../LESSONS.md)).
