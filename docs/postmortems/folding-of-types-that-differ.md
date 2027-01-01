# Bug: comparisons of a string with another type were folded

- Fix / issue: the commit that adds this file
- Symptom: the compiler replaced `"a" ne 1` by `true` and `"a" eq 1` by `false`, while it left `1 ne "a"` and
  `"a" lt 1` to the execution, which raises XPTY0004
- Specification: XQuery 3.1 §3.7.1 and JSONiq: a value comparison of types without such an operator is the error
  XPTY0004; only null can be compared with everything
- Trigger: a string literal on the left of `eq` or `ne`, and a number or a boolean on the right
- Root cause: folding relied on the comparison to raise an error for such types, but `Str.eq` returns false
- Repair: only constants of comparable types are folded
- Answers: none changes. `"a" ne 1` is `true` as before, because the execution compares with `Str.eq`, too. Whether
  this becomes the error of the specifications is an open decision of the maintainers, and then it has to be made in
  one place only.
- Why tests missed it: no test compared constants of different types
- Regression test: `ConstantFoldingTest.onlyComparableConstantsAreFolded` with all pairs of constants; it failed before
  the change and passes after it
- Lesson: an optimization decides by itself whether it may be applied, and not by an error that it expects
  ([Lessons](../LESSONS.md)).
