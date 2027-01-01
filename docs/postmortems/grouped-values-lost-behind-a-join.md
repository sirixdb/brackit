# Bug: after group by, only the first value of a variable was left behind a join or a second group by

- Fix / issue: the commit that adds this file
- Symptom: `for $a in (1,1) for $b in (5,6) let $g := 1 group by $g for $c in (1,2) where $g = $c return (fn:sum($b),
  fn:count($b))` returned 5 1 instead of 22 4; with two group by clauses `fn:count($a)` counted the first groups
- Specification: XQuery 3.1 §3.12.7: after the group by clause a variable that is no grouping variable has the values
  of all tuples of the group
- Trigger: a `group by` (or a `let` with a nested FLWOR expression) followed by a loop that becomes a join, or by a
  second `group by`, if the variable is used only after that
- Root cause: `GroupByAggregates` drops the values of variables that are not used any more, and looked for uses only
  in the operators directly after the grouping. Operators behind the join of which the grouping is an input, and those
  behind the next grouping, were not searched
- Repair: one search that follows the tuples, used by both rules that replace variables by aggregates
- Why tests missed it: the tests used the grouped variable in the `return` clause directly after the grouping
- Regression test: `NestedFlworTest`; 5 of 8 new cases failed before the change, all pass after it
- Lesson: a rule that removes what is not used must look at every consumer of the tuples ([Lessons](../LESSONS.md)).
