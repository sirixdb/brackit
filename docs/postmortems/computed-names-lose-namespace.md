# Bug: names computed from strings lost their namespace

- Fix / issue: the commit that adds this file
- Symptom: `element {"p:x"} {}` made an element with the local name `p:x` in no namespace and no declaration of p.
  Attributes and `rename node` did the same. With a default element namespace, `attribute x {1}` was in that namespace, so
  that `@x` did not find it. `element {"a b"} {}` wrote `<a b/>`, and `attribute {"xmlns"} {1}` a declaration.
- Specification: XQuery 3.1 §3.9.3.1 and §3.9.3.2: a string is converted to an expanded QName with the statically known
  namespaces (XQDY0074 if that fails). An attribute name without a prefix is in no namespace. XQDY0044 refuses xmlns and
  a wrong binding of xml. XQuery Update 1.0 §2.4.4 evaluates the new name of `rename` in the same way.
- Trigger: a computed name that is a string with a prefix, or an attribute under a default element namespace
- Root cause: the constructor of `QNm` with one string does not split the prefix off, so the branch for prefixes was never
  taken. Attributes used the rule of elements. `fn:QName` also refused a full stop, as a name in a query must.
- Why tests missed it: the tests spelled the names out or had no namespaces.
- Regression test: `ComputedNameTest`; 35 of 39 cases failed before the change, all pass after it
- Lesson: test names with a prefix and a default namespace ([Lessons](../LESSONS.md)).
