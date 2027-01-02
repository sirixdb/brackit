# Bug: true() eq false() was a syntax error

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `true() eq false()`, `true and $x`, `null = $x`, `{"a": true() eq $x}` and `true instance of xs:boolean`
  were syntax errors. `$x eq true` read the child named true of the context item. `5 and true()` returned 5.
- Specification: XQuery 3.1 §3.1.1 (a literal is a primary expression), JSONiq Extension to XQuery, "Literals"
  (true, false and null), XQuery 3.1 §3.8 (a logical expression yields a boolean)
- Trigger: one of the three literals, or `true()` or `false()`, as the first operand of any operator; a bare literal
  as any other operand
- Root cause: `JsoniqParser.exprSingle` returned the literal before it looked for an operator, and nothing read a
  literal below that level. `ConstantFolding` replaced `X and true()` by `X` even if `X` is not a boolean, which
  the parser had mostly hidden.
- Why tests missed it: the tests wrote `(true()) and (true())` with parentheses and did not say why.
- Regression test: `JsonLiteralTest`; 50 of 64 cases failed before the change, all pass after it.
  `literalsAreOperands` compares every operator and pair of operands with the same expression over variables.
- Choice: a word after a slash stays a name, `a/true`, as does a longer word, `true-x`.
- Lesson: parentheses that a test needs are a finding ([Lessons](../LESSONS.md)).
