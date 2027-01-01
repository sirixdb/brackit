# Bug: a projection could give an object one key twice

- Fix / issue: the commit that adds this file
- Symptom: `{"a": 1, "b": 2}{"a", "a"}` gave `{"a":1,"a":1}`, and so did `{0, "a"}`
- Specification: JSONiq data model: the keys of an object are distinct. `jn:project`, which the projection stands for,
  has each field of the object at most once. The field keeps the place where it is named first.
- Trigger: a projection that names a field twice, also by key and by position, or through a variable
- Root cause: the projection filled one entry per name without comparing them.
- Cost: names that are constants are compared when the query is compiled. Only a projection with a computed name or a
  position looks for duplicates in each row. It first built a table and a second object for each row. Now each name sets
  one bit of 64 by its hash, and only a name whose bit is taken is compared with those before it, so that nothing is
  allocated unless a name really repeats. Instructions and bytes per row:

  | Fields | Without the check | With a table | With the bits |
  |---|---|---|---|
  | 1 computed name | 572, 240 B | 1267, 632 B | 625, 240 B |
  | 5 computed names | 1768, 400 B | 3400, 1040 B | 1973, 400 B |
  | 20 computed names | 6302, 984 B | 11399, 2544 B | 7077, 984 B |
  | 1 position | 377, 216 B | 1072, 608 B | 430, 216 B |
  | 5 positions | 793, 280 B | 2425, 920 B | 998, 280 B |
  | 20 positions | 2328, 504 B | 7425, 2064 B | 3103, 504 B |
  | 20 constant names | 6282, 984 B | 6282, 984 B | 6282, 984 B |
- Why tests missed it: no test named a field twice.
- Regression test: `ObjectConstructorKeyTest.aFieldNamedTwiceIsOneField`; 9 of 10 cases failed before the change, all
  pass after it
- Lesson: check every place that makes an object for distinct keys ([Lessons](../LESSONS.md)).
