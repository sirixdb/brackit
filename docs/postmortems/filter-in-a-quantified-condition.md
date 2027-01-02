# Bug: a where clause in the condition of a quantified expression failed

- Fix / issue: the commit that adds this file
- Symptom: `some $x in (1, 2) satisfies (for $v in (1, 2) where $v eq $x return $v)` ended in bit:BIDY0001 "Could not
  resolve variable"
- Specification: XQuery 3.1 §3.17: the condition is an expression as any other
- Trigger: a FLWOR expression with a `where` clause after `satisfies`
- Root cause: the optimizer visited the sequences of a quantified expression but not its condition. It took the
  variables of the condition for free and moved the filter in front of the clause that binds them. The handlers of
  `try/catch` had the same fault ([write-up](errors-of-lazy-sequences-in-try.md)).
- Repair: the condition is visited as well
- Why tests missed it: their conditions were comparisons
- Regression test: `QuantifiedExprTest`; 5 of 6 cases failed before the change, all pass after it
- Lesson: put a FLWOR with a filter and a join into each place of each expression ([Lessons](../LESSONS.md)).
