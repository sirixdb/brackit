# Bug: an attribute with a namespace but no prefix was printed without it

- Fix / issue: the commit that adds this file
- Symptom: `<e>{attribute {QName("v", "x")} {1}}</e>` was printed as `<e x="1"/>`. With a second attribute x in another
  namespace the output had two attributes x and was no XML.
- Specification: XQuery 3.1 §3.9.3.2: an attribute in a namespace gets a prefix, which the implementation chooses, as the
  default namespace does not hold for attributes.
- Trigger: a computed name with a namespace and without a prefix, also in an insert, a rename or a replace
- Root cause: the element took the name without a prefix for one that needs no declaration.
- Repair: the element binds `ns0`, or `ns0_1` and so on if that is taken. The attribute alone keeps its name.
- Why tests missed it: no test had such a name.
- Regression test: `ComputedNameTest.aNamespaceOfAnAttributeHasAPrefix`; 6 of 7 cases failed before the change, all pass
  after it
- Lesson: for each combination of prefix and namespace, read the printed name again ([Lessons](../LESSONS.md)).
