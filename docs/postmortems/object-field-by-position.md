# Bug: a projection by position gave the value the name of another field

- Fix / issue: the commit that adds this file; found while looking at the other places that take a key
- Symptom: `{"a":1,"b":2,"c":3}{2}` gave `{"a":3}`. `{"a":1}{5}` and `{"a":1}.(5)` ended in an
  IndexOutOfBoundsException.
- Specification: Brackit's object projection (README, "JSON Object projection"): the result has the selected fields.
  A position outside of the object is an error, as it is for an array.
- Trigger: an integer selector in a projection whose place in the list is not the position of the field
- Root cause: the name was looked up with the loop variable instead of the selector. The list behind the object
  throws IndexOutOfBoundsException, and only its subclass for Java arrays was caught; `DArray` had been repaired
  for the same reason before, `ArrayObject` and array slices had not. `CompactObject` (parsed JSON) had no such clause at
  all; it followed in a second commit.
- Why tests missed it: no test selected a field by position.
- Regression test: `ObjectConstructorKeyTest.aFieldCanBeSelectedByPosition`, `aPositionWithoutAFieldIsAnError` and
  `aPositionWithoutAnEntryIsAnError`; 7 of 9 cases failed before the change, all pass after it
- Lesson: after a repair, search for the same catch clause or cast in the sibling classes
  ([Lessons](../LESSONS.md)).
