# Bug: xs:time had two midnights

- Fix / issue: the commit that adds this file
- Symptom: `xs:time('24:00:00') eq xs:time('00:00:00')` was false, `hours-from-time` of it gave 24, and it was the
  greatest time of the day
- Specification: XML Schema 1.0 Part 2 §3.2.8.2: 24:00:00 and 00:00:00 are the same value, and the second is the
  canonical form. F&O 3.1 §9.4.16 has the example `xs:time("24:00:00+01:00") eq xs:time("00:00:00+01:00")`, which is true.
- Trigger: the spelling 24:00:00 of `xs:time`; `xs:dateTime` already changed it into the start of the next day
- Root cause: the parser of `xs:time` checked the special hour but kept it. It also let 24:00:01 pass, and so did the one of `xs:dateTime`.
- Why tests missed it: no test compared the two spellings.
- Regression test: `ImplicitTimezoneTest`, cases with 24:00:00 and 24:00:01; 7 of 10 failed before the change, all pass
  after it
- Lesson: a second spelling of a value has to be changed into the first one where it is read
  ([Lessons](../LESSONS.md)).
