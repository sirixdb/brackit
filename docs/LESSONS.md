# Lessons from failures

Keep entries short and evidence-based: the broken assumption, what to apply next time, and the
repository evidence. For each new bug, add a [write-up](postmortems/TEMPLATE.md), a regression test
that fails on `master` before the fix, and a lesson here. Extend an existing lesson when the same
failure mode recurs rather than adding a near-duplicate — a list of near-duplicates is read by
nobody, which defeats the point of keeping it.

The load-bearing column is the middle one. The first column explains one bug; the second is the
only part that prevents the next one, so it names a check or a rule concrete enough to apply, not
"be more careful".

| Failure / broken assumption | Apply next time | Repository evidence |
| --- | --- | --- |
| A conditional PIT setting was treated as proof that minions inherited the test lane's JVM flags, although Surefire configuration parsing was disabled; only tests needing neither flag had exercised the lane. | When a lane inherits JVM configuration, verify it with a test that actually requires the module or preview flag, rather than only tests that pass without it. | Explicit `jvmArgs` in the [`pr-mutation` profile](../pom.xml) and the corrected [runtime flag contract](VERIFICATION.md#pr-mutation-testing). |
| A verification inventory counted corpus resources and benchmark dependencies without active consumers, promising checks and measurements the repository did not provide. | Before listing a layer, follow it to the consumer and check that it runs, asserts the claimed result, or times the claimed work; unused resources and dependencies are not evidence. | Corrected [verification layer map](VERIFICATION.md#layer-map) and the disabled, assertion-free [`QueryTest.testExtension`](../src/test/java/io/brackit/query/QueryTest.java) it stopped counting. |
| A comparison written by hand was trusted because its zero was right; the sign was reversed, and every consumer agreed with every other one on the wrong order. | Check `cmp` and `atomicCmp` of a type against a reference order computed without the engine, for every operator, and through `order by`, `fn:min` and `fn:max`. Prefer `Boolean.compare` and its relatives to nested conditionals. | [Write-up](postmortems/boolean-order-swapped.md), [`BoolTest`](../src/test/java/io/brackit/query/atomic/BoolTest.java) |
| A sign packed into a component byte took part in the comparison as if it were a magnitude, so negative durations sorted above positive ones. | Turn a packed value into its signed quantity before comparing it, and let a seeded generator produce both signs and the zero of each. | [Write-up](postmortems/negative-duration-order.md), [`AtomicOrderPropertyTest`](../src/test/java/io/brackit/query/atomic/AtomicOrderPropertyTest.java) |
| `Double.compare`, a total order for sorting, answered the comparison operators, which follow IEEE 754: NaN was greater than every number and the two zeros differed. | Keep the value comparison (`cmp`, may be unordered) apart from the total order (`atomicCmp`), and test NaN and both zeros through every consumer: operators, joins against the filtered product, grouping, `fn:distinct-values`, `fn:index-of`, `fn:deep-equal`. | [Write-up](postmortems/nan-and-negative-zero-order.md), [`NumericComparisonTest`](../src/test/java/io/brackit/query/expr/NumericComparisonTest.java) |
| Trailing zeros were stripped from a printed number without asking whether they belonged to the fraction or to the exponent, and fixed format patterns decided how many digits survived. | Test every printer of a value against its parser over random bit patterns, and check the notation itself with a pattern taken from the specification. Start from the shortest digits that read back, never from a fixed number of places. | [Write-up](postmortems/double-exponent-stripped.md), [`FloatingPointPrintTest`](../src/test/java/io/brackit/query/atomic/FloatingPointPrintTest.java) |
