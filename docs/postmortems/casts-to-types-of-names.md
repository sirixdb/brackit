# Bug: each string was a valid name

- Fix / issue: the commit that adds this file
- Symptom: `xs:QName('')`, `xs:QName('1a')`, `xs:NCName('a:b')`, `xs:ID('a b')` and `xs:language('')` were accepted, and
  `'a b' castable as xs:NCName` was true. `xs:token('  a   b ')` kept its whitespace. `fn:error(xs:QName(''))` raised an
  error without a code.
- Specification: F&O 3.1 §19.2 (err:FORG0001 if the value is not in the lexical space of the type, err:FONS0004 for an
  unknown prefix), XML Schema 1.1 Part 2 §3.4 (the types derived from xs:string and their whitespace), F&O 3.1 §3.1.1
  (the code of `fn:error` can be the empty sequence)
- Trigger: a cast of a string that is no name
- Root cause: the facets of the types were known, and the cast had a note that it does not check them
- Repair: the cast normalizes the whitespace and checks the names with the methods that the parser uses
- Why tests missed it: the tests cast valid names only
- Regression test: `CastToNameTypesTest`; 28 of 42 cases failed before the change, all pass after it
- Lesson: for each type, test a cast of a value that is not in its lexical space ([Lessons](../LESSONS.md)).
