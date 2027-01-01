# Bug: many adjacent texts took quadratic time

- Fix / issue: the commit that adds this file
- Symptom: `<r>{for $i in 1 to 100000 return text {"abcdefgh"}}</r>` took 7.3 s and allocated 40 GB
- Specification: XQuery 3.1 §3.9.1.3: adjacent texts of the content are one text; the same holds after an update
  (XQuery Update 3.0 §3.2.2)
- Trigger: many adjacent texts in an enclosed expression or in an insert, and a delete of the nodes between many texts
- Root cause: each text was joined with the text before it at once, and every join copied all characters read so far
- Repair: a constructor and the end of an update collect adjacent texts in one buffer and write them once
- Why tests missed it: no test had more than five adjacent texts. The fault was found while the same problem of many
  children was repaired
- Regression test: `AdjacentTextsTest` compares the bytes that each of 1,000 and 10,000 texts takes; its five cases
  failed before the change and pass after it
- Lesson: a loop that appends to a string is a quadratic one, also if the string is the value of a node
  ([Lessons](../LESSONS.md)).
