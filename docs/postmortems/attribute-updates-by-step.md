# Bug: updates of attributes were checked step by step

- Fix / issue: the commit that adds this file
- Symptom: `(delete node $e/@a, insert node attribute a {3} into $e)` ended in BIDY0200, "Attribute 'a' already exists".
  `rename node $e/@a as "b"` made a second attribute b, and with `delete node $e/@b` the query deleted the renamed one.
  A new name whose prefix was bound to another namespace got the prefix `p_1`. An element renamed into a namespace
  without a prefix was printed without it. An error came after the first updates had been applied.
- Specification: XQuery Update 1.0 §3.2.2: the document is checked after all updates (XUDY0021), and if it is invalid
  none is applied. XUDY0024: two updates bind a prefix of one element differently. XUDY0023: a new name binds a prefix to
  another namespace than the one in scope; the default namespace counts for elements.
- Trigger: two updates of one element, or one update with a name that the element has or a prefix that is bound
- Root cause: each update checked the names it found, and a renamed attribute was not checked at all. Attributes were
  deleted by name.
- Why tests missed it: a test took the error for delete and insert as right.
- Regression test: `AttributeUpdateTest`, with 3000 random lists of updates against their meaning; 40 of 68 cases failed
  before the change, all pass after it. 90 queries gave the answers of BaseX 10.7, but for its output of some prefixes.
- Lesson: check the state after all updates, before the first one ([Lessons](../LESSONS.md)).
