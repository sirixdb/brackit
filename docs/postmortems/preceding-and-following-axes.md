# Bug: preceding and following missed nodes beside the root element and around attributes

- Fix / issue: the commit that adds this file
- Symptom: `count(document {<!--c-->,<a/>}/a/preceding::node())` returned 0 instead of 1; `count(<r><a
  i="1"><b/></a><c/></r>/a/@i/following::node())` returned 1 instead of 2; `preceding` of an attribute returned nodes
  that follow it, and `preceding-sibling` of an attribute all children of its element
- Specification: XQuery 3.1 §3.3.2.1: `preceding` has the nodes of the tree before the context node without its
  ancestors, `following` those after it without its descendants, both without attributes; an attribute has no siblings
- Trigger: comments and processing instructions beside the root element; an attribute as context node
- Root cause: `preceding` started at the root element instead of the document node, and ran until it met the context
  node, which an attribute never is. `following` went on behind the element of an attribute and left out its content
- Repair: `preceding` starts at the root of the tree and stops at the element of an attribute; `following` starts with
  the content of that element; `preceding-sibling` of an attribute is empty. One question for the kind of the context
  node per step, nothing per node
- Why tests missed it: the tests used constructed elements and element steps
- Regression test: `AxesTest.axesHaveTheNodesOfTheModel` and `pathsCountReverseAxesBackwards` compare all 12 axes from
  every node of 60 generated trees with a list of all nodes in document order; both failed before the change and pass
  after it
- Lesson: test axes from every node against a simple model ([Lessons](../LESSONS.md)).
