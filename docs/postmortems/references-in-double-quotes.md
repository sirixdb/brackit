# Bug: double-quoted string literals kept character references as text

- Fix / issue: the commit that adds this file
- Symptom: `string-length("&#13;")` was 5, `"&lt;"` was the four characters `&lt;`, and `{"a&#65;":1}."aA"` found
  nothing. The same literals in single quotes were resolved.
- Specification: XQuery 3.1 §2.4.1 and §3.1.1: a string literal in either kind of quotation marks contains
  predefined entity references and character references; the JSONiq Extension to XQuery keeps this rule. XQST0090
  for a character that XML does not have, XPST0003 for a malformed reference.
- Trigger: `&` in a double-quoted literal of a query
- Root cause: the scanner for double quotes was written for JSON strings, which have escapes with a backslash but no
  references, and the query parser shared it with the JSON parser.
- Why tests missed it: the tests for references used single quotes; the one with double quotes only parsed the query
  and did not look at the value.
- Regression test: `CharacterReferenceTest`; 42 cases failed before the change, all pass after it
- Choice: an ampersand that cannot start a reference, because neither `#` nor a name with `;` follows, stays a
  character in double quotes, while single quotes refuse it. `JsonTest.ampersandInFieldAndValue` demands that JSON
  such as `{"bar & baz": "foo & bar"}` is a query. JSON data that is parsed by a function has no references at all.
- Lesson: when one scanner serves two languages, each rule needs a test in both, and a test of a literal has to
  compare its value ([Lessons](../LESSONS.md)).
