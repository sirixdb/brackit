# Bug: elements took the default namespace of a new parent

- Fix / issue: the commit that adds this file
- Symptom: `element {QName("u", "e")} {<c/>}` printed `<e xmlns="u"><c/></e>`, which is read back with `c` in the
  namespace `u`. A part of a parsed document lost its namespace: with `<c xmlns="w"><d/></c>`, `<e>{$doc/*}</e>` printed
  `<e><d/></e>`. `resolve-QName` with such an element gave the wrong namespace, too.
- Specification: XQuery 3.1 §3.9.1.3 and §3.9.4: the copy of a node keeps its name, and its in-scope namespaces have a
  binding for it. Without a prefix and a namespace, no default namespace is in scope.
- Trigger: a parent with another default namespace, which only a computed name, a part of another tree or an explicit
  `xmlns` gives
- Root cause: only an element that is in a namespace declared it, and only if it was constructed right there. A copy
  took over the declarations of the copied elements, but not what they had from outside.
- Repair: a copy compares the two default namespaces once, and its elements declare their own only if these differ. A
  constructed element asks for the default namespace of its parent only if a name around it is computed.
- Cost: no allocation. `<a><b/><c/></a>` takes 1425 instructions instead of 1344, `<a>x</a>` 557 instead of 559.
- Why tests missed it: updates and renames had such tests, constructors only compared names before printing.
- Regression test: `ComputedNameTest`, with random trees that are printed, read back and compared; 13 of the 17 new
  cases failed before the change, all pass after it
- Lesson: read the output back and compare the names whenever two trees are put together ([Lessons](../LESSONS.md)).
