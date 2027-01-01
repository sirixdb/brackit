# Bug: a group by inside a let clause joined the variables of the outer expression

- Fix / issue: the commit that adds this file
- Symptom: `for $a in (5,6) let $x := for $b in (1,1,2) group by $b return $a return fn:count($x)` returned 3 3
  instead of 2 2; if the outer variable was returned, it came back several times
- Specification: XQuery 3.1 §3.12.7: group by joins the variables of the tuple stream of its own FLWOR expression;
  variables from outside keep their value
- Trigger: a FLWOR expression with `group by`, without parentheses, as the value of a `let` clause
- Root cause: the optimizer makes the nested expression a part of the outer pipeline. `GroupByAggregates` then took
  all variables of the pipeline for variables of the nested expression
- Repair: `LetBindToLeftJoin` notes the variables of the nested expression at its group by clauses; the others are
  left alone. The operators do not change
- Why tests missed it: the tests of nested groupings returned only variables of the nested expression
- Regression test: `NestedFlworTest`; 4 of the 6 new cases failed before the change, all pass after it
- Lesson: if a rewriting moves a clause into another expression, the clause must keep its own scope
  ([Lessons](../LESSONS.md)).
