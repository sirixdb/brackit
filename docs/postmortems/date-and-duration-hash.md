# Bug: dates and durations could not be keys

- Fix / issue: the commit that adds this file
- Symptom: `distinct-values`, `group by` and an equality join over dates, times or durations ended in a
  RuntimeException, "Not implemented yet"
- Specification: F&O 3.1 §14.2.1 (fn:distinct-values: two values are the same if `eq` is true), XQuery 3.1 §3.12.7
  (group by); equality is the one of F&O 3.1 §8.2.4 (durations) and §9.4 (dates and times: the same point in time,
  whatever the timezone is)
- Trigger: a value of one of the eleven types, in any place that hashes its keys
- Root cause: `AbstractDuration.hashCode` and `AbstractTimeInstant.hashCode` were placeholders that throw. The join
  table kept one table per type, which would have lost matches between the duration types once they could be hashed.
- Why tests missed it: keys in tests were strings and numbers.
- Regression test: `DateAndDurationHashTest`; all 12 cases failed before the change, all pass after it. It compares
  `equals` and `hashCode` for all pairs of values, and a join with the comparison it stands for.
- Lesson: a value class that defines `equals` needs a test of its hash over pairs that are equal but written
  differently ([Lessons](../LESSONS.md)).
