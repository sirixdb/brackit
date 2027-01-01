# Bug: a path step could only return nodes or atomic items

- Fix / issue: the commit that adds this file
- Symptom: `<x/>/{"a": 1}` ended in a ClassCastException or in XPTY0004, and so did functions, and sequences that
  have an object or an array in them
- Specification: XQuery 3.1 §3.3.1.1: a step that returns no nodes returns its items in order; nodes and other items
  together are XPTY0018, and a step before the last one that returns other items is XPTY0019
- Trigger: an object, an array or a function as the result of the last step
- Root cause: the step told nodes from atomic items, and took everything that is not atomic for a node to sort
- Repair: the step asks whether an item is a node. `fn:reverse([1, 2])`, which ended in an
  ArrayIndexOutOfBoundsException, returns the array.
- A second commit: `<x/>/[1, 2]` returned 1 and 2, because the iterator of an array returns its entries. The compiler
  now wraps a step that can return an array; steps to nodes and functions with atomic results are as before.
- Why tests missed it: paths and JSON were tested separately
- Regression test: `PathStepItemsTest`; 10 of 15 cases failed before the first change and 10 of 29 before the second,
  all pass after them
- Lesson: the opposite of a node is not an atomic item, there are arrays, objects and functions, too
  ([Lessons](../LESSONS.md)).
