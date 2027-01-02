# Bug: midnight in the last representable year wrapped around

- Fix / issue: the commit that adds this file
- Symptom: `xs:dateTime('32767-12-31T24:00:00')` gave `-32768-01-01T00:00:00`.
- Specification: XML Schema 1.1 Part 2 §3.3.7.2 maps 24:00:00 to midnight of the following day. F&O 3.1 §8.1.1
  permits implementation limits on years. A cast beyond Brackit's year limit raises FORG0001.
- Trigger: parsing 24:00:00 on the last day of the last representable year.
- Root cause: the lexical year was checked before the midnight normalization incremented the short year.
- Why tests missed it: the earlier limit checks covered lexical years and date arithmetic, but not the dateTime
  lexical mapping across the year boundary.
- Regression test: `DateTimeLimitsTest.midnightAtYearLimit` observed the wrapped year before the repair and checks
  the valid midnight and ordinary time immediately before the limit.
- Lesson: check a representation's bounds after lexical normalization as well as before it ([Lessons](../LESSONS.md)).
