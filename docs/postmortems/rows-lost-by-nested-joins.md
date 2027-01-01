# Bug: rows of the outer loop were lost or repeated if a let clause had a loop without a result

- Fix / issue: the commit that adds this file
- Symptom: `for $a in (1,2) let $x := for $b in (1,3) where $b = $a for $c in (1,5) where $c = $a return $c return $a`
  returned 1 instead of 1 and 2; with an empty second `for` inside, rows came back once per inner row
- Specification: XQuery 3.1 §3.12.3: a let clause binds its variable once for each tuple, also to the empty sequence;
  it never removes or repeats a tuple
- Trigger: a FLWOR expression as the value of a `let` clause, without parentheses, with two or more `for` clauses or a
  join
- Root cause: the optimizer runs the nested expression as part of the outer pipeline, where each operator must keep an
  iteration without a result alive with exactly one tuple. The operators inside the left input of a join were not told
  so, a join there dropped the iteration, and `for` passed one empty tuple per input tuple instead of one per
  iteration
- Repair: `IterationChecks` marks all operators of the pipeline, including those inside joins; the cursor of `for`
  passes the empty tuple on only if the iteration has no other. Without a check variable the operators do the same
  work as before, apart from two fields per input tuple
- Why tests missed it: the tests had one join and one `for` clause in the nested expression
- Regression test: `NestedFlworTest`; 7 of 7 new cases failed before the change, all pass after it
- Lesson: an invariant that all operators of a pipeline must keep needs one place that marks them all
  ([Lessons](../LESSONS.md)).
