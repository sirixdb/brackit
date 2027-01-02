# Bug: false() was greater than true()

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: `xs:boolean('0') lt xs:boolean('1')` was `false`. The same order reached `le`, `gt`, `ge`, the
  general operators, `order by`, `fn:min` and `fn:max`.
- Specification: F&O 3.1 §7.2.2 op:boolean-less-than and §7.2.3 op:boolean-greater-than; XQuery 3.1 §3.7.1,
  §3.7.2, §3.12.8
- Trigger: `for $b in (true(), false()) order by $b return $b` returned `true false`
- Root cause: `Bool.cmp` and `Bool.atomicCmpInternal` returned the sign of `other - this`. Every consumer reads
  the sign of `this - other`, so each of them was reversed, and consistently so.
- Why tests missed it: `eq` and `ne` use only the zero, and no test compared two different booleans with an
  ordering operator, sorted booleans or aggregated them.
- Regression test: `BoolTest`, `mvn test -Dtest=BoolTest`; 9 of its 11 cases failed before the change, all pass
  after it
- Lesson: test a hand-written comparison against the reference order for every pair of a small domain
  ([Lessons](../LESSONS.md)).
