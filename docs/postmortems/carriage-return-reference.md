# Bug: '&#13;' became a line feed

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `string-to-codepoints('a&#13;b')` returned 97 10 98, and `&#x85;` and `&#x2028;` in a string literal became
  a line feed as well. In a direct constructor the reference kept its character unless it stood in an enclosed
  literal, but a carriage return written there was not normalized. `'&#9;'` at the end of a query, and every invalid
  reference, was reported as "Format specifier '%s'".
- Specification: XQuery 3.1 A.2.3.1 (line endings are normalized on input, before parsing), §3.1.1 and §3.9.1.3
  (a character reference stands for its character)
- Trigger: a reference to U+000D, U+0085 or U+2028 in a string literal; a query with CR or CR LF inside a constructor
- Root cause: the normalization ran in the translator over the value of a string literal, in which the references had
  already been replaced, and it did not run anywhere else. The scanner of references demanded four characters after
  `&#`, and its error messages had more placeholders than arguments.
- Why tests missed it: no test had a reference to a control character or a query with CR.
- Regression test: `CharacterReferenceTest`; 22 of 32 cases failed before the change, all pass after it. It puts every
  character of the basic plane into a literal, an attribute and an element.
- Choice: the specification permits the rule of XML 1.0 or of XML 1.1. The one of XML 1.0 leaves U+0085 and U+2028
  in the query as they are, so that no character is lost.
- Lesson: normalize input at its entrance, once ([Lessons](../LESSONS.md)).
