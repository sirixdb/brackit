# Bug: arithmetic on durations lost parts of a day, signs and operand orders

- Fix / issue: the commit that adds this file
- Symptom: `xs:dayTimeDuration('P1D') * 0.5` was P1D and `xs:dayTimeDuration('PT1M') div 4` was PT0S, and so the average
  of P1D and P2D was P2D. `xs:dayTimeDuration('-P1D') div xs:dayTimeDuration('P1D')` was 1. Sums of more than 292,000
  years wrapped around. `0.5 * xs:dayTimeDuration('P1D')` and `xs:dayTimeDuration('P1D') + xs:date('2020-01-01')` raised
  err:XPTY0004, and `xs:date('2020-01-01') + xs:date('2020-01-02')` was the difference of the two. A duration of length
  zero was printed as -PT0S, and the xs:duration as P0M.
- Specification: F&O 3.1 §8.4 (the operators work on the length of the duration in seconds or months), §8.1.1 (overflow:
  err:FODT0002, NaN: err:FOCA0005), XQuery 3.1 appendix B.2 (both orders for `*` and `+`, only `-` between two dates), XML
  Schema 1.1 Part 2 §3.3.6 (the canonical zero is PT0S)
- Trigger: a fraction as the factor, a divisor that does not divide each of the days, hours and minutes, a negative
  duration in a quotient
- Root cause: days, hours, minutes and microseconds were scaled and rounded on their own; the quotients were those of the
  absolute values
- Repair: the operators work on the length, in a double where it is exact and in a decimal beyond it. The sum keeps days
  and the time of day apart, so that no sum overflows.
- Why tests missed it: they used factors and divisors for which the parts have no rest
- Regression test: `DurationArithmeticTest`; 45 of 66 cases failed before the change, all pass after it. A property test
  compares 20,000 sums, differences, products and quotients with exact arithmetic.
- Lesson: a value of several parts is scaled as a whole. Test with operands for which each part has a rest
  ([Lessons](../LESSONS.md)).

## Infinite divisors and the decimal path

The decimal fallback introduced a representation-dependent failure: dividing a duration of at least 100,000 days
by either infinity tried to construct a decimal from infinity. F&O 3.1 §8.4.7 requires zero for either sign of
infinity, for every duration magnitude and sign. Division now resolves infinity before choosing its numeric
representation. Multiplication already rejects infinity before conversion, and year-month division already
returns zero at that boundary.

The earlier infinity test used one day and therefore exercised only the double path.
`DurationArithmeticTest.divisionByEitherInfinityIsZero` checks direct arithmetic and query dispatch at the
precision threshold, the long-to-decimal threshold and the largest duration, with both operand signs. Its oracle
is the specified PT0S result, rejecting both a raw Java exception and a signed or nonzero result.
