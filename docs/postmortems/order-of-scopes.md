# Bug: a query with many variables in nested loops failed to compile

- Fix / issue: the commit that adds this file
- Symptom: `java.lang.IllegalArgumentException: Comparison method violates its general contract!` instead of an
  answer, for queries with a comparison whose operand has 32 or more references to variables of nested loops
- Specification: XQuery 3.1 §2.3.1: a query is evaluated, or raises an error with a code; an internal exception is
  neither
- Trigger: 32 or more references in an operand or join input, in scopes of different depth; the sort algorithm checks
  the order only from this size on
- Root cause: `Scope.compareTo` compared the positions of two scopes at their own level, not at the level where their
  paths part, so that it was no order
- Repair: the scopes are compared below their common ancestor. The removal of duplicates after the sort compared with
  the first element only and now compares with the one before
- Why tests missed it: the tests had fewer references; smaller inputs are sorted without the check
- Regression test: `NestedFlworTest.expressionsWithManyVariablesAreSorted` with two queries found by random queries;
  it failed before the change and passes after it
- Lesson: a comparison of positions in a tree must start at the common ancestor ([Lessons](../LESSONS.md)).
