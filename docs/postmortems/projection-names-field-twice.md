# Bug: a projection could give an object one key twice

- Fix / issue: the commit that adds this file
- Symptom: `{"a": 1, "b": 2}{"a", "a"}` gave `{"a":1,"a":1}`, and so did `{0, "a"}`
- Specification: JSONiq data model: the keys of an object are distinct. `jn:project`, which the projection stands for,
  has each field of the object at most once. The field keeps the place where it is named first.
- Trigger: a projection that names a field twice, also by key and by position, or through a variable
- Root cause: the projection filled one entry per name without comparing them.
- Cost: names that are constants are compared when the query is compiled. Only a projection with a computed name or a
  position looks for duplicates in each row.
- Why tests missed it: no test named a field twice.
- Regression test: `ObjectConstructorKeyTest.aFieldNamedTwiceIsOneField`; 9 of 10 cases failed before the change, all
  pass after it
- Lesson: check every place that makes an object for distinct keys ([Lessons](../LESSONS.md)).
