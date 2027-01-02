# Bug: try/catch let the errors of lazy sequences pass

- Fix / issue: the commit that adds this file
- Symptom: `try {(1, 2 div 0)} catch * {3}` and `try {for $v in (1, 0) return 1 div $v} catch * {3}` raised the error
  instead of catching it. `try {1 div 0} catch * {for $v in (1, 2) where $v eq 1 return $v}` ended in bit:BIDY0001
  "Could not resolve variable".
- Specification: XQuery 3.1 §3.15: a dynamic error in the try clause is caught, and the handler is an expression as any
  other
- Trigger: a sequence of more than one expression or a FLWOR in the try clause, a `where` in the catch clause
- Root cause: the try clause returned a lazy sequence, which raised its errors when the expression was left. The
  optimizer visited the list of error names of a handler instead of its body, and so did not know its variables.
- Repair: the items of the try clause are evaluated before it is left, and the optimizer visits the handler
- Cost: a try clause that returns several items keeps them in memory. One item costs nothing.
- Why tests missed it: their try clauses raised the error while the first expression was evaluated
- Regression test: `TryCatchTest`; 8 of 14 cases failed before the change, all pass after it
- Lesson: an expression that catches, releases or restores something has to evaluate its operand completely
  ([Lessons](../LESSONS.md)).

## Pending updates of an abandoned branch

Materializing the try clause also collects its pending updates. Catching its error without dropping those updates
allowed `(delete json $d[0], error())` to delete an entry even when the handler returned the empty sequence.
XQuery Update Facility 3.0 §7.5 gives the expression only the pending updates of the selected clause.

`TryCatchExpr.evaluate` now saves the incoming pending-update count and drops additions on both QueryException
and StackOverflowError before selecting a handler. The same boundary covers eager evaluation, lazy iteration and
`evaluateToItem`. Successful try clauses retain their updates; earlier updates and selected-handler updates
remain pending. Nested failures unwind to their own saved counts.

The compiler currently rejects updating try/catch clauses, including the textual example above.
`QuerySnapshotTest.onlySelectedBranchesContributeUpdates` executes composed public expressions and checks array state for successful tries,
failed tries, prior updates, handler updates, nested failures and unmatched inner handlers.
`failedExtensionBranchesDiscardOnlyTheirUpdates` checks eager and lazy extension failures of both exception
kinds while preserving a caller's pending update. These use the selected-clause rule as the oracle and reject
both leaked abandoned updates and cleanup that erases earlier updates. Previous try tests asserted result items
only and therefore missed this state change.
