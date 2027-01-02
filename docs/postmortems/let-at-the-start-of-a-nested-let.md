# Bug: a let whose expression starts with let lost or repeated rows

- Fix / issue: the commit that adds this file
- Symptom: `for $a in 1 let $x := let $y := for $b in () return $b return $a return $x` returned nothing instead of 1;
  with three values for $b it returned 1 three times
- Specification: XQuery 3.1 §3.12.3: a `let` clause adds one variable to each tuple and changes their number in no
  case
- Trigger: a `let` whose expression starts with another `let` that has a loop
- Root cause: a rule that joins two nested loops into one (`LeftJoinLifting`) also took the join of the inner `let`,
  and dropped the step that puts its items together
- Repair: the rule leaves the joins of a `let` alone; the next rule puts them one after the other
- Why tests missed it: no test had this form, and the generator of `NestedLoopsTest` began each nested expression with
  `for`. Two XMark test classes also switched the optimizer rules off for all later classes; they now restore them
- Regression test: `NestedLoopsTest` also starts with `let` and failed before the change; a new case in
  `NestedFlworTest`; 1.6 million queries had no difference after the change
- Lesson: check which forms a generator cannot produce ([Lessons](../LESSONS.md)).
