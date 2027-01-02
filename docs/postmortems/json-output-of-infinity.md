# Bug: INF and NaN were written into JSON output

- Fix / issue: the commit that adds this file
- Symptom: `[xs:double('INF')]` was written as `[INF]` and `{"a": xs:double('NaN')}` as `{"a":NaN}`, which no JSON
  parser reads; likewise by `bit:serialize`
- Specification: XSLT and XQuery Serialization 3.1 §9 (JSON output method) and the error list: a numeric value that
  JSON cannot represent, such as infinity or NaN, MUST raise SERE0020
- Trigger: one of the three values in an array or object that is serialized
- Root cause: every number was written with its XPath string value. That is JSON for all numbers but these three.
- Why tests missed it: no test serialized a special value inside of JSON.
- Regression test: `StringSerializerTest.aNumberThatJsonDoesNotHaveIsAnError`, `theHandlerOfBlocksWritesNoOtherNumbers`
  and `TupleSerializerSpillContextTest.numbersThatJsonDoesNotHaveSurvive`; 8 cases failed before the change, all pass
  after it
- Choice: outside of arrays and objects the output is not JSON, and INF stays INF there, as in the adaptive method
  (§10). Output that was already written before the error stays written: the serializer streams.
- Also repaired: a sort or grouping that spills to disk wrote such an object as JSON and then failed to read it. It
  now keeps a reference to the object.
- Lesson: when a serializer is made stricter, look for the places that use it as a storage format
  ([Lessons](../LESSONS.md)).
