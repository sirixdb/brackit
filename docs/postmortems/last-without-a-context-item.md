# Bug: fn:last without a context item ended in an internal error

- Fix / issue: the commit that adds this file
- Symptom: `last()` and `[1, 2][last()]` raised bit:BIDY0001 "Could not resolve variable fs:last". With a context item
  of the query, `last()` failed as well instead of returning 1.
- Specification: F&O 3.1 §15.2: err:XPDY0002 if the context item is absent; XQuery 3.1 §2.1.2: the size of the context
  that an application sets is 1
- Trigger: `last()` outside of a filter and a path
- Root cause: the table of variables had an object for this case and did not return it
- Repair: it returns the object, as for `position()`
- Left: in Brackit, `$x[…]` is the lookup in an array and `$x[?…]` the filter, so that `[1, 2][last()]` has no focus
- Why tests missed it: they used `last()` in filters
- Regression test: `ContextOutsideOfAFocusTest`; 8 of 11 cases failed before the change, all pass after it
- Lesson: test each function of the context without one ([Lessons](../LESSONS.md)).
