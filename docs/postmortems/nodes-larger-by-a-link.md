# Bug: a link to the previous sibling made navigation in large trees slower

- Fix / issue: the commit that adds this file
- Symptom: `count($d/r/g/a/b)` over 100,000 elements took 7 to 13 % longer than before, with the same number of calls
  and comparisons and the same allocation
- Specification: a requirement of the project: a repair does not make navigation slower
- Trigger: [the repair of the quadratic append](append-walks-all-siblings.md) for a tree that is larger than the cache
- Root cause: each element, text and comment had a field more and with it 8 bytes more, which every path has to load
- Repair: the link uses the memory of the number that orders the roots of different trees. Only a root needs this
  number: one that can have children has a field for it, every other one keeps it in place of its position among
  siblings. The first child links to the last one, so that a parent needs no field for it
- Cost: an element takes 48 bytes again, a text and a comment 32. A single text, comment, attribute or processing
  instruction that is created without a parent takes 24 bytes more for its number
- Why tests missed it: the time was measured for the build of a tree and for paths over 1,500 nodes, which fit into the
  cache
- Regression test: `SiblingLinksTest.linksTakeNoMemory` measures the size of each kind of node
- Lesson: a field in every node is a cost for every path ([Lessons](../LESSONS.md)).
