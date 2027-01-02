# Bug: fn:sum of an empty group was empty

- Fix / issue: the commit that adds this file
- Symptom: `for $a in (1,2,3) let $b := for $c in (2,3,3) where $c eq $a return $c return fn:sum($b)` returned 2 and 6
  instead of 0, 2 and 6
- Specification: F&O 3.1 §14.4.5: the sum of no items is the second argument, and 0 if there is none
- Trigger: `fn:sum` of a variable that the optimizer aggregates together with a `group by`, or with the join that it makes
  of a nested loop, and a group without an item
- Root cause: the aggregate of groups was created with the empty sequence as the sum of no items
- Repair: it is created with 0
- Why tests missed it: groups without an item were tested with `fn:count` only
- Regression test: `AggregateArgumentTest`; 5 of 18 cases failed before the change, all pass after it. One of them
  compares the five aggregates of random groups with those of `($b)`, which is not aggregated with the groups.
- Lesson: compare each rewriting of the optimizer with the same query in a form that is not rewritten, also for no items
  ([Lessons](../LESSONS.md)).
