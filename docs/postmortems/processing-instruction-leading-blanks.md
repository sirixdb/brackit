# Bug: a processing instruction kept leading blanks that it cannot have

- Fix / issue: the commit that adds this file
- Symptom: `string(processing-instruction p {"   x"})` was `"   x"`; likewise after `replace value of node`, and for
  a constructed instruction that was inserted. Written and parsed again, the value was `"x"`.
- Specification: XQuery 3.1 §3.9.3.5: leading whitespace is removed from the content of a computed processing
  instruction. XML 1.0 §2.6: the whitespace after the target is a separator and not part of the data.
- Trigger: a computed processing instruction, or `replace value of` one, with content that starts with whitespace
- Root cause: the constructor checked the content for `?>` only, and `replace value of` had a check of its own with the
  same gap. Both use one function now.
- Why tests missed it: no test had content with leading blanks.
- Regression test: `ReplaceValueTest.blanksInFrontOfAProcessingInstructionAreRemoved`; 7 of 11 cases failed before
  the change, all pass after it
- Choice: for `replace value of` the rule is taken from the constructor, since a value with leading blanks cannot be
  written as XML.
- Lesson: an update that writes a value needs the same rule as the constructor of the node
  ([Lessons](../LESSONS.md)).
