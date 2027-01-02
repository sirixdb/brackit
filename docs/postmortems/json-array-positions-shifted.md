# Bug: (delete json $a[0], delete json $a[1]) deleted the wrong entry

- Fix / issue: the commit that adds this file; found while repairing `delete json`
- Symptom: `(delete json $a[0], delete json $a[1])` on `[1,2,3]` left `[2]` instead of `[3]`. On `[1,2]` it deleted
  the first entry and then failed with FORG0006. `(insert json 9 into $a at position 0, delete json $a[0])` deleted
  the inserted entry. Two insertions of one new key failed after the first one had been applied.
- Specification: JSONiq Extension to XQuery, "Update primitives" and "Applying updates": the positions are resolved
  against the array before the updates, several deletions of one position are one deletion, and the order of the
  updates does not affect the result. Object-key conflict checks are described by
  [`PendingObjectUpdates.addInOrder`](../../src/main/java/io/brackit/query/update/json/op/PendingObjectUpdates.java).
- Trigger: a query with two or more updates of one array, at least one of which inserts or deletes
- Root cause: the updates were applied one after the other with the positions as written, so that each insertion
  or deletion shifted the entries that the following ones meant.
- Why tests missed it: no test had two updates of one array.
- Regression test: `JsonUpdateTest.positionsReferToTheArrayBeforeTheUpdates`, `severalUpdatesMayNotCreateTheSameKey`
  and `updatesOfOneArrayAgreeWithTheModel` (seed 20270103, 300 random sets of updates); 12 of 15 cases failed
  before the change, all pass after it
- Lesson: a list of updates needs a test with a model of the original data ([Lessons](../LESSONS.md)).

## Range views

The grouping also has to cover different array values that share storage. A range starting at index 1 and its
array named the same entry with different identities and positions. Deleting index 0 through both therefore
shifted the second target. The earlier tests used one target instance and missed aliases.

`JsonInsertedContentTest.aliasedPositionsUseOneSnapshot` checks original-position updates through the array,
overlapping views, and nested views, including duplicate deletion, replacement suppression, insertion and append.
`aliasedReplacementsConflictBeforeMutation` checks JNUP0009 and unchanged data on failure. Their oracle is the
same JSONiq update snapshot rule as above. Backing storage identity and absolute offsets now govern ordering and
selector identity together; append captures the original end as an insertion position.
