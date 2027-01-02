# Bug: equal durations of different types were different

- Fix / issue: the commit that adds this file
- Symptom: `index-of(xs:duration('P1Y'), xs:yearMonthDuration('P12M'))` was empty, although `eq` is true for the two
- Specification: F&O 3.1 §8.2.4 op:duration-equal compares durations of all three types by their months and seconds;
  §14.2.1 (fn:distinct-values) and §14.2.2 (fn:index-of) use `eq`, and XQuery 3.1 §3.12.7 (group by) fn:deep-equal
- Trigger: `xs:duration` together with one of its two subtypes, or the zero of the two subtypes
- Root cause: every duration type had an atomic code of its own, and values with different codes are never equal. The
  numeric types share one code.
- Why tests missed it: the comparisons were tested with `eq`, which does not look at the code.
- Regression test: `DurationComparisonTest.theTypeOfADurationDoesNotMatter` (all 6 cases failed before) and
  `AtomicOrderPropertyTest.durationsOfDifferentTypes`, which compares `eq`, `equals` and the order; both pass after the
  change
- Lesson: `equals` and `eq` have to agree for every pair of types for which `eq` is defined
  ([Lessons](../LESSONS.md)).
