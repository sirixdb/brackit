# Bug: negative durations compared as if the sign were a magnitude

- Fix / issue: the commit that adds this file; found by the property test written for the boolean order
- Symptom: `xs:dayTimeDuration('-P1D') lt xs:dayTimeDuration('P1D')` was `false`, and so was
  `xs:dayTimeDuration('-P2D') lt xs:dayTimeDuration('-P1D')`. `xs:yearMonthDuration` behaved the same.
  `-PT0S eq PT0S` was `false`.
- Specification: F&O 3.1 §8.2.1 to §8.2.5
- Trigger: any comparison, `order by`, `fn:min` or `fn:max` with a negative duration
- Root cause: both classes keep the sign in bit 7 of a component. The comparison read a set bit as the larger
  value although it marks the negative one, and it compared the magnitudes of two negative values without
  turning the result round. `xs:duration` ignored the sign in its total order.
- Why tests missed it: the duration tests cover arithmetic and printing; none ordered a negative value.
- Regression test: `AtomicOrderPropertyTest` (seed 20270101) and `DurationComparisonTest`; 13 of their 15 cases
  failed before the change, all pass after it
- Lesson: a packed sign bit has to be decoded before it takes part in an order ([Lessons](../LESSONS.md)).
