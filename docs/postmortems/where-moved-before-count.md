# Bug: a where clause after count was evaluated before it

- Fix / issue: the commit that adds this file
- Symptom: `for $a in (2,1) count $c where $a eq 1 return $c` returned 1 instead of 2
- Specification: XQuery 3.1 §3.12.6: the count clause numbers the tuples of its input stream; a where clause after it
  removes tuples but does not change the numbers
- Trigger: a `where` directly or later after `count`, with a condition on variables from before `count`
- Root cause: `SelectPullup` moves a selection towards the start of the pipeline and stopped one operator too late: in
  front of the count instead of behind it
- Repair: it stops behind the count
- Why tests missed it: the only tests of count had no where clause after it
- Regression test: `NestedFlworTest`; 3 of 6 new cases failed before the change, all pass after it
- Lesson: a rule that moves an operator needs a test for each operator it must not cross ([Lessons](../LESSONS.md)).
