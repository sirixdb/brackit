# Bug: building an element with many children took quadratic time

- Fix / issue: the commit that adds this file
- Symptom: `<r>{for $i in 1 to 30000 return <c/>}</r>` took 7.3 s, ten times as many children a hundred times as long
- Specification: none gives a time. An append, an insert next to a child, a replacement and a delete of one child have
  the same cost for each number of siblings
- Trigger: every append to a node of the built-in store; a delete, a replacement, an insert before a child and a step
  to the previous sibling
- Root cause: a child knew only the next sibling and a parent only its first child, so that the last child and the
  sibling before were searched from the first child on
- Repair: a parent keeps its last child and a child the sibling before it. One method links two children, and every
  change goes through it
- Cost: an element, a text and a comment took 8 bytes more, which [another repair](nodes-larger-by-a-link.md) took back.
  30,000 children take 2 ms instead of 7,300 ms
- Why tests missed it: no test built a node with more than a few hundred children
- Regression test: `SiblingLinksTest` counts how often a link between siblings is read for 1,000 and 10,000 children;
  eight of its tests failed before the change and pass after it. Random updates are compared with a list
- Not changed: an attribute is still compared with all attributes of its element, because their names must differ
- Lesson: count the work for two sizes of the input ([Lessons](../LESSONS.md)).
