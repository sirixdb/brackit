# Bug: serializing a stored decimal expanded its exponent

- Fix / issue: the commit that adds this file
- Symptom: a stored decimal with value `1E+1000000000` inside a JSON array caused an OutOfMemoryError.
- Specification: XSLT and XQuery Serialization 3.1 §9, numeric values may use any JSON number representation and
  infinity and NaN must raise SERE0020.
- Trigger: a numeric implementation supplied by a store that has a compact `toString()` and a plain XPath string value.
- Root cause: the check for non-finite numbers also changed the text used to serialize numbers from `toString()` to
  `stringValue()`. The latter expands the decimal exponent.
- Why tests missed it: the built-in numbers used by the tests have the same two representations.
- Regression test: `StringSerializerTest.storedDecimalWithHugeExponent` reproduces the failure in a 64 MiB JVM.
  `ordinaryNumbersRoundTrip` checks the established text and reads it back for 1,000 seeded sets of finite numbers.
- Repair: restore `toString()` in the shared numeric output method. Both serializers use it, as do the callers of
  `StringSerializer`, including `bit:serialize` and `ParserStream`.
- Lesson: test JSON output with numeric implementations supplied by a store and with compact exponent representations
  ([Lessons](../LESSONS.md)).
