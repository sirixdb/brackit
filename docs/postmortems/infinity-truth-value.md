# Bug: if (xs:double('INF')) then 1 else 2 returned 2

- Fix / issue: the commit that adds this file; found while testing SirixDB against Brackit 1.0-alpha11
- Symptom: INF and -INF of xs:double and xs:float were false in conditions, `where`, `some`, `not()` and
  `boolean()`, while `xs:boolean(xs:double('INF'))` was true
- Specification: XQuery 3.1 §2.4.3 rule 5: false if the number is NaN or equal to zero, otherwise true
- Trigger: an infinite xs:double or xs:float where a truth value is needed
- Root cause: `Dbl.booleanValue` and `Flt.booleanValue` excluded infinity together with NaN.
- Why tests missed it: `NumericCorrectnessTest.floatEffectiveBooleanValue` demanded the wrong answer for INF
  without naming a source. It now demands true and cites the section.
- Regression test: `EffectiveBooleanValueTest.infinityAndEveryOtherDoubleIsTrue`; 5 of its cases failed before the
  change, all pass after it. `floatingPointNumbersAgreeWithTheirCast` (seed 20270105) compares 20000 random bit
  patterns of each type with the cast to xs:boolean.
- Lesson: an expectation without its section of the specification may pin a fault; NaN and infinity are two cases ([Lessons](../LESSONS.md)).
