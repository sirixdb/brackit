# Bug: function(*) matched no function

- Fix / issue: the commit that adds this file
- Symptom: `$f instance of function(*)` raised bit:BIDY0001 "KindTest translation not implemented yet", a parameter of
  the type `function(*)` rejected each function, an annotation in front of the type ended in an endless loop or in a
  ClassCastException, and the output of a function raised bit:BIDY0005
- Specification: XQuery 3.1 §2.5.5.3: `function(*)` matches any function, and arrays are functions. Serialization 3.1
  §2: err:SENR0001 for a function in the output.
- Trigger: the type `function(*)`, or a function as the result of a query
- Root cause: the translator had no case for function types. The analyzer translated `function(*)` to one signature and
  compared that with the signature of the function. Its loop over annotations did not advance.
- Repair: `AnyFunctionType` matches functions, and arrays and objects, which can be called with a position or a key
- Left: tests for a signature, `function(xs:integer) as xs:integer`, raise bit:BIDY0005 as not implemented; they need
  the subtype relation of sequence types
- Why tests missed it: no test used a function type
- Regression test: `FunctionTypeTest`; 23 of 28 cases failed before the change, all pass after it
- Lesson: test each kind of type in all places of a type: `instance of`, `treat as`, `typeswitch`, parameters and
  results ([Lessons](../LESSONS.md)).
