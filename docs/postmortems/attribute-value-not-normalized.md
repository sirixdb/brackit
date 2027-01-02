# Bug: a direct attribute constructor kept raw tabs and line feeds

- Fix / issue: the commit that adds this file
- Symptom: an attribute value written with a tab or a line break, as in an attribute that spans two lines, kept
  these characters, and the serializer wrote them as `&#x9;` and `&#xA;`
- Specification: XQuery 3.1 §3.9.1.1 step 1 refers to attribute value normalization, XML 1.0 §3.3.3: each tab, line
  feed and carriage return in the value is a space, a character reference keeps its character. Enclosed expressions
  and computed constructors are not normalized.
- Trigger: a tab or line break between the quotation marks of an attribute, outside of an enclosed expression
- Root cause: the scanner returned the characters of the value as they were; only line endings had been normalized.
- Why tests missed it: the test for line endings pinned the line feed for attributes as well.
- Regression test: `CharacterReferenceTest.writtenWhitespaceInAnAttributeIsASpace` and `writtenLineEndingsAreNormalized`;
  2 tests failed before the change, all pass after it
- Lesson: an expected value that is the same for all places hides the places with a rule of their own; look up
  each place ([Lessons](../LESSONS.md)).
