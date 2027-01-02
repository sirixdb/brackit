# Bug: numbers were read in the spellings of Java

- Fix / issue: the commit that adds this file
- Symptom: `xs:double('1d')` was 1, `xs:double('0x1p3')` was 8, `xs:float('Infinity')` was INF and `+NaN` was NaN, so
  `<a>1d</a> = 1` was true. `xs:integer('+-1')` was -1, and `xs:integer('٣')` and `xs:decimal('٣')` were 3.
- Specification: XML Schema 1.0 Part 2 §3.2.3 (decimal), §3.2.4 and §3.2.5 (float, double: a decimal numeral with an
  optional exponent, INF, -INF or NaN), §3.3.13 (integer); F&O 3.1 §19.2: any other string is FORG0001. `+INF` is new
  in XML Schema 1.1; XQuery 3.1 leaves the version to the implementation.
- Trigger: a string or untyped value with a suffix `d` or `f`, a hexadecimal numeral, `Infinity`, a signed NaN, two
  signs, or digits outside of ASCII
- Root cause: the strings were given to `Double.parseDouble`, `Integer.parseInt` and `BigDecimal`, and only what these
  refused was looked at again. Their grammars are larger than the one of XML Schema.
- Why tests missed it: tests for invalid numbers used words that Java refuses as well.
- Regression test: `NumericLexicalSpaceTest`; 33 of 110 cases failed before the change, all pass after it. One test
  compares 200000 random strings with the grammar.
- Choice: `+INF` stays an error. Brackit follows XML Schema 1.0: it refuses the year 0000 and has no
  `xs:dateTimeStamp`, both of which are different in 1.1.
- Lesson: a parser of the platform defines its own language; compare it with the grammar of the specification on
  random strings of the characters that both use ([Lessons](../LESSONS.md)).
