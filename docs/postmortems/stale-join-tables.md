# Bug: joins in nested loops used a table of an earlier row, or numbered and grouped the wrong rows

- Fix / issue: the commit that adds this file
- Symptom: `for $a in 1 let $x := for $c at $p in (2,1) for $e in (0,1) where $e < $a for $d in 2 where $p != $d and
  $p = $d return 5 return [$x]` returned [5] instead of []; `for $a in (0,1) let $x := 1 count $n for $d in $x where
  $d eq $n and $d = $a return $d` returned 1 instead of nothing
- Specification: XQuery 3.1 §3.12: each clause works on the tuples that the clause before it returns
- Trigger: two or more joins in one FLWOR expression whose right inputs depend on an outer variable, or a join behind
  `count`, `group by` or `order by`
- Root cause: a join keeps the table of its right input until a counter changes. The rule that places the counter
  stopped at the wrong operator inside another join, took the variables that a join binds again for new ones, and let
  the counter start again with each outer iteration. Another rule moved `count`, `group by` and `order by` into the
  input of a join, where they saw other tuples
- Repair: the counter stands behind the operator that the right input depends on and runs on; no clause is moved
  across one that sees all tuples. A nested `let` also keeps the check variables of all enclosing expressions, which
  an earlier commit of this series had lost
- Why tests missed it: the join tests had one join and a right input without outer variables
- Regression test: `NestedFlworTest` (6 new cases failed before the change) and `NestedLoopsTest`, which compares
  random queries with and without parentheses; 4.7 million queries had no difference after the change
- Lesson: compare random queries in a form that is rewritten with one that is not ([Lessons](../LESSONS.md)).
