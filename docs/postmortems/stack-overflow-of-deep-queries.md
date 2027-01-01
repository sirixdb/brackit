# Bug: deep queries and endless recursion ended in a StackOverflowError

- Fix / issue: the commit that adds this file
- Symptom: `declare function local:f($x) {1 + local:f($x + 1)}; local:f(1)`, a query with some thousand nested
  parentheses, operators, arrays, elements or clauses, and the output of a deeply nested array ended in a
  StackOverflowError, which `try/catch` did not catch and which an application does not expect
- Specification: XQuery 3.1 §2.3.1: each dynamic error has a code. The codes of errors for the limits of an
  implementation are its own.
- Trigger: expressions, calls or values nested deeper than the stack of the thread allows
- Root cause: only the evaluation of the body of a function turned the error into bit:BIDY0006. The arguments, the
  result, the compiler and the serializer did not.
- Repair: the compiler, the execution of a query and the serializer raise bit:BIDY0006, and `try/catch` catches it
- Cost: none for queries without the error
- Why tests missed it: a test threw the error in the one place that caught it
- Regression test: `DeepNestingTest`; 19 of 19 cases failed before the change, all pass after it
- Lesson: generate nested queries of each form, much deeper than a person writes them ([Lessons](../LESSONS.md)).
