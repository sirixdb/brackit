# Bug: reading the result of an updating query evaluated its updates again

- Fix / issue: the commit that adds this file
- Symptom: `for $k in ("a", "b") return rename json $d.$k as $k || "x"` applied its updates, and then
  `Query.serialize` raised the error of a missing field. With updates that can be repeated nothing was raised, but they
  stayed pending, and the next query of the same context applied them: `for $i in (4, 5) return append json $i into $d`
  appended 4, 5, 4, 5.
- Specification: XQuery Update Facility 1.0 §2.4 and §3.2.2: a query is one snapshot, and its updates are applied once
- Trigger: updates in a FLWOR expression whose result is read, which `Query.serialize` always does
- Root cause: `Query.run` read the lazy sequence once to collect the updates, applied them, and returned the same
  sequence. Each reading evaluates the expression again, now on the changed data.
- Repair: an updating query returns the items of the first reading
- Cost: a list for the items of an updating query, of which there are none unless an extension returns some. Queries
  without updates are not changed.
- Why tests missed it: the tests of updates ran the query with `evaluate` and never read its result
- Regression test: `QuerySnapshotTest.readingTheResultUpdatesNothing` and `itemsOfAnUpdatingExpressionAreKept`; 2 of 2
  failed before the change, all pass after it
- Lesson: a lazy sequence with effects must not leave the scope in which it is evaluated ([Lessons](../LESSONS.md)).
