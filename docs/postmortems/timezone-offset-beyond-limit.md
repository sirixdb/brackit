# Bug: casts accepted timezone offsets beyond fourteen hours

- Fix / issue: the commit that adds this file
- Symptom: `xs:dateTime('2020-01-01T00:00:00+14:01')` returned a value with an invalid timezone.
- Specification: XML Schema 1.1 Part 2 §3.3.7.2–§3.3.14.2, the timezone fragment accepts offsets in the inclusive
  range -14:00 through +14:00. An invalid cast raises FORG0001.
- Trigger: an offset of either sign with hour above 14, or hour 14 and nonzero minutes.
- Root cause: the shared timezone parser checked hours and minutes independently against time-of-day limits.
- Why tests missed it: they used ordinary offsets and did not cross the joint hour/minute boundary.
- Regression test: `DateTimeLimitsTest.timezoneLimits` failed for each of the eight date and time types and checks
  both signs on either side of the valid offset limit.
- Lesson: test the combined bounds of related components, including both signs, for all callers of a shared parser
  ([Lessons](../LESSONS.md)).
