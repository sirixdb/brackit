# Bug: grouping dropped the second argument of an aggregate

- Fix / issue: the commit that adds this file
- Symptom: after `group by`, `fn:sum($e, "none")` of no items returned nothing instead of `"none"`, `fn:max($v, $c)`
  ignored the collation, and `fn:sum($v, $v)` ended in an IllegalStateException
- Specification: F&O 3.1 §14.4.5: the second argument of `fn:sum` is the sum of no items; §14.4.3 and §14.4.4: that of
  `fn:max` and `fn:min` is the collation
- Trigger: such a call, with the prefix `fn`, of a variable that is not a grouping variable
- Root cause: the optimizer replaced each call of an aggregate function by an aggregate of the grouping, which has no
  second argument
- Repair: calls with one argument are replaced, others are left as they are
- Why tests missed it: aggregates with two arguments were tested without grouping only
- Regression test: `AggregateArgumentTest`; 3 of 7 cases failed before the change, all pass after it
- Lesson: a rewriting has to check that it covers the whole signature of a function ([Lessons](../LESSONS.md)).
