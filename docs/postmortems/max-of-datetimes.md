# Bug: no minimum or maximum of xs:dateTime

- Fix / issue: the commit that adds this file
- Symptom: `max((xs:dateTime('2020-01-01T10:00:00'), xs:dateTime('2020-01-01T11:00:00')))` ended in FORG0006
- Specification: F&O 3.1 §14.4.3 and §14.4.4: every type for which `gt` is defined is allowed
- Trigger: fn:min or fn:max, or the aggregate of a group, over `xs:dateTime`
- Root cause: the list of types named `xs:date` twice and `xs:dateTime` not at all
- Why tests missed it: no test used the type.
- Regression test: `ImplicitTimezoneTest`, two cases; both failed before the change and pass after it
- Lesson: test a function over the whole list of types that the specification gives
  ([Lessons](../LESSONS.md)).
