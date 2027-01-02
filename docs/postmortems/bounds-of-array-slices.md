# Bug: bounds and steps of array slices that were not plain small numbers

- Fix / issue: the commit that adds this file
- Symptom: `$a[0:count($b)]` ended in a NullPointerException, `$a[0:"x"]` in a ClassCastException, `$a[::0]` used up
  all memory, `[1,2,3,4,5][::-2]` and `[1,2][5::-1]` ended in FORG0006, and `[1,2,3][-4::2]` returned the wrong entries
- Specification: README: slices are those of Python. There, bounds outside of the array are clamped, the step counts
  from the first position, and a step of zero is an error. Brackit raises FORG0006 for it, as for a wrong index.
- Trigger: see the symptoms
- Root cause: the analyzer resolved the names in the last bounds only if there were two of them, but the parser always
  gives three. Each of the six combinations of bounds had a loop of its own, which ended only if it met position -1.
- Repair: all bounds are analyzed and checked, and two loops are left, one for each direction
- Why tests missed it: they had literals, and steps that end at the first entry
- Regression test: `ArraySliceTest` with all slices of arrays of up to four entries against a model of Python's rules;
  9 of 24 cases failed before the change, all pass after it
- Lesson: if a small model defines the answer, compare with it on all small inputs ([Lessons](../LESSONS.md)).
