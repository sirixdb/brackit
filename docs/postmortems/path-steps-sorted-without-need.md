# Bug: paths from several nodes sorted nodes that were in order

- Fix / issue: the commit that adds this file
- Symptom: `$x/b/c/d` from 1,500 nodes compared nodes 8,994 times, 2,998 before the repair of the order, and took
  0.48 instead of 0.31 ms. `$d//b/c/d` always did, and returned no node before it had read all
- Specification: XQuery 3.1 §3.3.1.1 demands the order, not a sort. `spec/PATH-document-order.md` (PATH-101 to
  PATH-103) says when the order is known and what may be compared otherwise
- Trigger: a path that starts with several nodes, and each step after `//`, `following-sibling` or a reverse axis
- Root cause: the optimizer knew only whether a path starts with one node. Everything else was collected and sorted
  after each step, which takes two comparisons for each node even if the order is right
- Repair: the rules are applied step by step at compile time, and for the value of a variable at run time. Where they
  leave something open, each input node is compared once with the next one, and only the results for nodes inside of
  each other are collected. Other results are compared with their neighbour only where the results for two input nodes
  meet, and ordered runs are merged
- Cost: 1,500 nodes: `$x/b/c/d` 2,998 comparisons, `$d//b/c/d` 1,499, `$d//a/@x` and every path of `child`,
  `attribute` and a last `descendant` step from one node none. Some paths with a right answer make up to one comparison
  for each input node where the old engine made none: it left out a check that the answer depends on, for example before
  `following-sibling` from several nodes and before `child` after `following`
- Why tests missed it: no test counted comparisons
- Regression test: `PathWorkTest` counts the calls of a store, 46 of its cases failed before; `NodeRunsTest` gives the
  exact work of a merge; `AxesTest.pathsReturnEachNodeOnceInDocumentOrder` compares random paths, with predicates and
  variables now, with a list of all nodes
- Lesson: a store may compare nodes by a walk; count the calls, not only the time ([Lessons](../LESSONS.md)).
