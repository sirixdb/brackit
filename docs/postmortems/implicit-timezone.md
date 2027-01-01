# Bug: dates without a timezone had no consistent order

- Fix / issue: the commit that adds this file
- Symptom: `xs:date('2020-01-01') eq xs:date('2020-01-01Z')` was false, `xs:date('2020-01-01') lt xs:date('2020-01-01Z')`
  was true, and so was `xs:date('2020-01-01') lt xs:date('2020-01-01+01:00')`, which is an hour earlier. In a mixed list,
  a could be less than b while b was less than a, and `xs:gMonthDay('--01-28+05:45') eq xs:gMonthDay('--12-28')` was true.
- Specification: F&O 3.1 §9.4: a value without a timezone is compared as if it had the implicit timezone of the dynamic
  context. XQuery 3.1 §2.1.2 leaves the value to the implementation. Decision of the maintainer: it is always UTC.
- Trigger: a comparison, order, hash or join in which one value has a timezone and the other has none
- Root cause: the comparison followed the partial order of XML Schema (14 hours to both sides, otherwise undecided) and a
  tie-break made the undecided ones different. The context had an implicit timezone, the one of the machine, that only
  the adjust functions used.
- Why tests missed it: the tests pinned the partial order for pairs of values and never looked at three of them.
- Regression test: `ImplicitTimezoneTest`; 21 of 27 cases failed before the change, all pass after it. It checks
  symmetry, transitivity and the agreement with `equals` and `hashCode` over random values of all eight types.
  `LocalTimezoneTest` runs the same queries under six timezones of the machine.
- Cost: the order of two values with the same timezone or none reads the same fields as before. With different
  timezones, and for a hash, the point in time is now a number that is computed without allocating.
- Lesson: an order needs a property test over mixed values, because each pair can look right on its own
  ([Lessons](../LESSONS.md)).
