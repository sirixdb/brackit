# Bug: one point in time in two timezones was two values

- Fix / issue: the commit that adds this file
- Symptom: `index-of(xs:time('12:00:00Z'), xs:time('13:00:00+01:00'))` was empty, although `eq` is true for the two.
  `order by` was not affected (the message of the commit says so by mistake): it compares with `lt` and `eq`.
- Specification: F&O 3.1 §9.4 (equality of dates and times is the one of the points in time), §14.2.2 (fn:index-of
  uses `eq`), XQuery 3.1 §3.12.8 (order by: equal keys are ordered by the next key, or keep the order of the input)
- Trigger: equal dates or times that are written with different timezones
- Root cause: the total order of these types looked at the fields and the timezone when the comparison had found no
  difference.
- Why tests missed it: the tests of the order used one timezone for all values.
- Regression test: `DateTimeTest.onePointInTimeInTwoTimezones`; 2 of 8 cases failed before the change, all pass after
  it; the others pin what was right
- Lesson: a tie-break inside of a comparison turns equal values into different ones
  ([Lessons](../LESSONS.md)).
