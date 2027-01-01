# Bug: a document constructor lost content that came through a variable

- Fix / issue: the commit that adds this file
- Symptom: `string(document {for $t in ('x', 'y') return $t})` was empty and `document {let $x := 5 return $x}` printed
  nothing. Two variables gave the value of the wrong one, and a typed variable gave XPTY0004.
- Specification: XQuery 3.1 §3.9.3.3: the content is the value of the enclosed expression.
- Trigger: a variable that is bound inside of `document { … }`
- Root cause: the constructor always put the new document on the tuple, while the compiler leaves a place for it only if
  the content appends to the document directly. All variables bound in the content were therefore read one place too early.
  Element constructors ask the compiler whether the place exists.
- Why tests missed it: documents were only constructed from literals and element constructors.
- Regression test: `DocumentConstructorTest.contentWithVariables`; all 13 cases failed before the change and pass
  after it
- Lesson: run each constructor with content that binds a variable ([Lessons](../LESSONS.md)).
