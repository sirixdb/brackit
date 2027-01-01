# Bug: NaN compared as the greatest number, negative zero as smaller than zero

- Fix / issue: the commit that adds this file; found by the property test written for the boolean order
- Symptom: `xs:double('NaN') gt 1` and `xs:double('NaN') eq xs:double('NaN')` were `true`, `-0e0 eq 0e0` was
  `false`. Joins, `fn:index-of` and `fn:distinct-values` followed.
- Specification: F&O 3.1 §4.3.1 to §4.3.3 (IEEE 754 comparison); §14.2.1, §14.2.2 and §14.2.3 for the functions
- Trigger: a comparison with NaN, or of the two zeros
- Root cause: `Double.compare` is the total order that sorting needs. It answered the value comparisons too,
  which need the partial order of IEEE 754.
- Why tests missed it: NaN was tested for `order by`, `fn:min` and `fn:max` only, each of which handles it before
  it compares. The comment on grouping named the difference between the zeros and worked around it there.
- Regression test: `AtomicOrderPropertyTest` (seed 20270101) and `NumericComparisonTest`; 14 cases failed before
  the change, all pass after it. The joined and the filtered plan are compared with each other.
- Lesson: a value comparison and a total order are two contracts ([Lessons](../LESSONS.md)).
