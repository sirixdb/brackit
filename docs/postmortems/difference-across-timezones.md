# Bug: the difference of dates and times lost the timezone

- Fix / issue: the commit that adds this file
- Symptom: `xs:date('2020-01-01') - xs:date('2020-01-01+01:00')` gave `-P-1D`, which is no duration, and
  `xs:time('08:00:00+09:00') - xs:time('17:00:00-06:00')` gave `PT0S`
- Specification: F&O 3.1 §9.7.2 to §9.7.4: the difference of the two points in time, with the implicit timezone for a
  missing one. The examples there are `-P1D` for these two times, and `P5DT7H` for
  `xs:date('2000-10-15-05:00') - xs:date('2000-10-10+02:00')`, where Brackit gave `P6D`.
- Trigger: two dates, or two times, with different timezones
- Root cause: both values were brought to UTC in their own type. A date has no hours and a time has no day, so what the
  shift had moved there was lost, while the comparison that decided the sign still saw it.
- Why tests missed it: the tests subtracted values of one timezone.
- Regression test: `ImplicitTimezoneTest.differences`, and `aDifferenceLeadsBack` for 20000 random pairs; 5 cases failed
  before the change, all pass after it
- Lesson: take the examples of the specification as tests for each operator
  ([Lessons](../LESSONS.md)).
