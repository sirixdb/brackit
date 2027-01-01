# Bug: paths returned nodes twice or in the wrong order

- Fix / issue: the commit that adds this file
- Symptom: `<r><a/><b/><c/></r>/*/following-sibling::*/name()` returned b c c instead of b c; `let $r :=
  <r><a><b><x/><y/></b><z/></a></r> return ($r,$r/a)/*/*/name()` returned b z x y instead of b x y z
- Specification: XQuery 3.1 §3.3.1.1: the nodes of each step are returned in document order without duplicates
- Trigger: `following` or `following-sibling` after a step with several nodes; a child step after `following`,
  `ancestor`, `preceding` or any nodes that contain each other
- Root cause: the optimizer left out the sort after every forward step. That is right only if no input node contains
  another, and for the following axes only if there is one input node
- Repair: the optimizer keeps track of both properties. If it does not know whether a path starts with one node, this
  is checked once per path, not per node
- Cost: the first repair sorted a path from several nodes after each step, 1,500 nodes and three steps 0.31 ms before
  and 0.48 ms after. [The next one](path-steps-sorted-without-need.md) took this back
- Why tests missed it: the tests went down from one node
- Regression test: `AxesTest.pathsReturnEachNodeOnceInDocumentOrder` compares 4,800 random paths with the model; it
  failed before the change and passes after it
- Lesson: state the condition under which a sort may be left out, and test it with random paths
  ([Lessons](../LESSONS.md)).
