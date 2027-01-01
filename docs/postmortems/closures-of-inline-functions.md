# Bug: inline functions found their variables in the tuple of the caller

- Fix / issue: the commit that adds this file
- Symptom: a function that uses a variable around it worked only if it was called where it was written. Returned from a
  function, given to one, or taken from a sequence, it ended in bit:BIDY0002 "Could not resolve variable", or it read
  another variable: `local:ap(7, 8, function($x) {$x - $y})` with `$y := 5` failed, and with other parameters it
  calculated with them. `let $v := 1 return ($v, count(function() {1}))` failed without any variable in the function.
  After `function($x) {$x}`, `$x` meant the parameter.
- Specification: XQuery 3.1 §3.1.7: the closure of an inline function has the values of all variables in scope, and its
  parameters are in scope in its body only
- Trigger: see the symptoms
- Root cause: a call put all values of its own tuple up to the function in front of the arguments. The translator
  went on with the variables of the function for the rest of the query, and the analyzer did not close their scope.
- Repair: the expression that creates the function takes the values of the variables that the body uses along
- Cost: a function without variables of its surroundings is the same object each time, as before. Otherwise one object
  and one array are allocated when it is created; a call does not copy the tuple of the caller any more.
- Why tests missed it: they called functions right where they were written
- Regression test: `InlineFunctionTest`; 13 of 21 cases failed before the change, all pass after it
- Lesson: test a value of a new kind by moving it: return it, pass it, and store it in a sequence
  ([Lessons](../LESSONS.md)).
