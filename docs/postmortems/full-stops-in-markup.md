# Bug: no full stop in the names of direct constructors and processing instructions

- Fix / issue: the commit that adds this file
- Symptom: `<a.b/>` and `<e a.b="1"/>` were syntax errors, `<?a.b v?>` and `processing-instruction {"a.b"} {"v"}` ended
  in XQDY0041, and `processing-instruction("a.b")` in a path ended in XPTY0004
- Specification: XML 1.0 §2.3 and Namespaces in XML §3: a full stop is a character of a name, but not its first one.
  XQuery 3.1 §3.9.1 and §3.9.3.5 use these names.
- Trigger: a name with a full stop in markup, or in a string that names a processing instruction
- Root cause: `$x.a` accesses a field, so the parser ended every name at a full stop, also where no expression can be.
  The test for names in strings had the same limit.
- Repair: names in a start tag, an end tag and a processing instruction, and names that come from strings, take the full
  stop. Names in paths, of variables and of functions, and names after `element`, `attribute` and
  `processing-instruction`, end at it as before; `element {"a.b"} {}` is the way to write those.
- Why tests missed it: none had such a name.
- Regression test: `ComputedNameTest.fullStopsInMarkupAndStrings`; 11 of 21 cases failed before the change, all pass
  after it
- Lesson: an extension of a language has to be limited to the places where its syntax can stand
  ([Lessons](../LESSONS.md)).
