# Bug: a context applied the updates of an earlier query again

- Fix / issue: the commit that adds this file; found while repairing `delete json`
- Symptom: after `delete json $d[0]` on `[1,2,3]`, running `1 + 1` with the same `QueryContext` left `[3]`. The
  updates that a failed query had collected before its error were applied by the next query.
- Specification: XQuery Update Facility 1.0 §2.4 (a query is one snapshot) and §3.2.2 upd:applyUpdates; a query
  that raises an error applies nothing
- Trigger: a `BrackitQueryContext` that is used for more than one query, the first of which is updating
- Root cause: nothing ever emptied the update list of a context, neither after it had been applied nor after an
  error.
- Why tests missed it: every test creates its own context for a query that updates.
- Regression test: `QuerySnapshotTest`; 5 of 5 cases failed before the change, all pass after it
- Lesson: state that outlives a query needs a test with a second query ([Lessons](../LESSONS.md)).
