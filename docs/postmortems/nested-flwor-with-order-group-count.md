# Bug: order by, group by and count of a nested FLWOR expression ran over all outer iterations

- Fix / issue: the commit that adds this file
- Symptom: `for $a in (2,1) return for $b in (1,2) order by $b return $a*10+$b` returned 21 11 22 12 instead of 21 22
  11 12; `group by` joined rows of different outer iterations and `count` went on counting
- Specification: XQuery 3.1 §3.12: the clauses of a FLWOR expression work on the tuple stream of that expression;
  §3.12.9: the return clause is evaluated once per tuple
- Trigger: a FLWOR expression that is directly the `return` of another one, without parentheses, and has one of the
  three clauses
- Root cause: `TopDownPipeline` made one pipeline of both expressions. This is right for `for`, `let` and `where`,
  which see one tuple at a time, but not for clauses that see all tuples
- Repair: such an expression keeps a pipeline of its own
- Why tests missed it: nested expressions were tested in parentheses, which prevented the merge
- Regression test: `NestedFlworTest`; 6 of 7 cases failed before the change, all pass after it
- Lesson: a rewriting that merges two expressions needs a list of the clauses for which it is right
  ([Lessons](../LESSONS.md)).
