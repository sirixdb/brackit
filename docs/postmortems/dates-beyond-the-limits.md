# Bug: dates and durations beyond the limits crashed or wrapped around

- Fix / issue: the commit that adds this file
- Symptom: `xs:date('4294967296-01-01')` and `xs:duration('PT4294967296S')` ended in a NumberFormatException, also with
  `castable as`. `xs:date('2020-01-01') + xs:dayTimeDuration('P2147483647D')` was 20649-06-21,
  `xs:date('32767-12-31') + xs:dayTimeDuration('P1D')` was -32768-01-01, and
  `xs:dayTimeDuration('P2147483647DT24H')` was P-2147483648D.
- Specification: F&O 3.1 §8.1.1 and §9.1.1: an implementation can limit the values; beyond the limits the arithmetic
  raises err:FODT0001
- Trigger: a component of more than 2^31, or a date that leaves the years -32767 to 32767
- Root cause: the components were parsed without a check of their size, and the years and days were added in an int and
  cut to a short
- Repair: one method parses the components and raises err:FORG0001, as for the components that were too large before; the
  addition checks the year each time it changes. A time of day no longer walks through the months of the duration.
- Choice: err:FORG0001 for a literal beyond the limits, as it was for years between 32768 and 2147483647
- Why tests missed it: no test used a value beyond the limits; random queries found it
- Regression test: `DateTimeLimitsTest`; 31 of 38 cases failed before the change, all pass after it. A property test
  compares 4,000 additions with the calendar of the JDK.
- Lesson: each conversion to a smaller type is either proven to fit or checked ([Lessons](../LESSONS.md)).
