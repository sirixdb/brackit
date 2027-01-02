# Release notes: repairs of the query engine

What a user saw before these repairs (commit `63a4b651`), and what happens now. Each line is one fault. The queries in
"Answers that change" were run with both versions. The write-ups are in [postmortems](postmortems).

## Faults

### Comparisons, truth values and numbers

- **Order of booleans:** `true` sorted before `false`. Now `false` comes first, in comparisons and in `order by`.
- **Negative durations:** they compared as if they were longer than positive ones. Now they compare by signed length.
- **NaN and negative zero:** NaN was equal to itself and `-0.0` was less than `0.0`. Now NaN equals nothing, and the
  zeros are equal, also in joins.
- **Doubles and floats as text:** `1.0e10` was printed as `1.0E1`, and digits were cut off. Now the shortest text that
  reads back as the same value is printed.
- **Truth value of decimals:** `if (0.5)` was false. Now only zero is false.
- **Truth value of infinity:** `if (xs:double('INF'))` was false. Now it is true.
- **`true`, `false` and `null` as operands:** `true() eq false()` was a syntax error, and `5 and true()` gave 5. Now
  they
  work with every operator.
- **Spelling of numbers:** `1d`, `0x1p3`, `Infinity`, `+-1` and digits of other scripts were read as numbers. Now they
  raise FORG0001.
- **Integer division:** `-7 idiv 2e0` gave -4, large results were cut to 32 bits, and a division by zero gave INF. Now
  the
  result is truncated and exact, or FOAR0001 or FOAR0002.
- **`round-half-to-even`:** it ignored a negative precision and rounded some doubles wrongly. Now each precision works.
- **Constant comparisons:** `"a" ne 1` was decided when the query was compiled, but `1 ne "a"` when it ran. Now both are
  decided when it runs; no answer changes.

### Dates, times and durations

- **No timezone:** comparisons used a partial order while timezone adjustment used the machine's timezone.
  See the [implicit timezone contract](../README.MD#implicit-timezone) for the new behavior.
- **Equal points in time in two timezones:** `distinct-values`, `group by` and joins took them for two values or failed.
  Now they are one value.
- **Hash of dates and durations:** `distinct-values`, `group by` and joins ended in a RuntimeException. Now they work.
- **Durations of different types:** `index-of` did not find `P12M` for `P1Y`. Now it compares by value.
- **`24:00:00`:** `xs:time` kept it and also accepted `24:00:01`. Now it is midnight, and `24:00:01` raises FORG0001.
- **Differences across timezones:** a date minus a date could give `-P-1D`. Now the distance of the points in time is
  exact.
- **`max` and `min` of `xs:dateTime`:** they raised FORG0006. Now they return the value.
- **Limits:** years and durations that are too large ended in a NumberFormatException or wrapped around. Now they raise
  FORG0001, FODT0001 or FODT0002.
- **Arithmetic on durations:** fractions of days were lost, signs were wrong, and `2 * duration` was refused. Now the
  result is computed from the length.

### Casts, types and names

- **Casts from `null` and to `xs:QName`:** `xs:int(null)` raised an internal error, and `xs:QName(1)` was accepted. Now
  both raise XPTY0004.
- **Casts to types of names:** `xs:QName('1a')` and `xs:NCName('a:b')` were accepted. Now they raise FORG0001.
- **Whitespace in `xs:token` and `xs:normalizedString`:** it was kept. Now it is collapsed or replaced as in XML Schema.
- **Types of variables:** `let $a as xs:integer := 1` raised XPST0008. Now the type is known and checked.
- **`function(*)`:** it raised an internal error. Now it matches every function.
- **`instance of` and `treat as`:** an error in the operand became `false` or XPDY0050. Now the error itself is raised.
- **`string()` of objects, arrays and functions:** it ended in a ClassCastException. Now it raises JNTY0024 or FOTY0014.

### JSON values

- **Keys of objects:** `{true: 1}` and `{1: 1}` ended in a ClassCastException. Now every atomic value becomes a string
  key.
- **Projection by position:** `{"a":1,"b":2,"c":3}{2}` returned the value under the wrong name. Now the name is right.
- **Projection with a repeated name:** the result had the key twice. Now it has it once.
- **Position outside of an object:** it ended in an IndexOutOfBoundsException. Now it raises FORG0006.
- **Array slices:** some bounds were refused or gave wrong entries, and a step of 0 never ended. Now slices are those of
  Python, and a step of 0 raises FORG0006.
- **INF and NaN in JSON output:** they were written without quotes, which is no JSON. Now they raise SERE0020.
- **Missing fields:** `{}.a` as an operand of `typeswitch`, `jn:keys` or a comparison with `null` failed. Now it is the
  empty sequence.

### JSON updates

- **Selector of the wrong kind in `delete json`:** it ended in an internal exception or did nothing. Now it raises
  JNUP0007 or JNUP0016.
- **Selector of the wrong kind in `replace json value of`:** the same.
- **Target of `delete json` that is no object or array:** it ended in a ClassCastException or an XML code. Now it raises
  JNUP0008.
- **Target of `replace json value of` that is no object or array:** the same.
- **Targets, positions and content of `insert`, `append` and `rename json`:** they were not checked, and position -1
  appended. Now they raise the JSONiq codes.
- **Positions in an array that the same query changes:** they moved with each update. Now they are those before the
  query.
- **Updates on a context that is used again:** they were applied again by the next query, also after an error.
  See the [update lifecycle](../README.MD#mutable-json-with-update-expressions) for result reuse and failure semantics.
- **Two replacements of one field:** the last one won silently. Now they raise JNUP0009.
- **Two renamed fields of one object:** they raised XUDY0015. Now they work.
- **Delete and insert of one key:** it was refused. Now only the final object must not have a key twice.
- **Sequences in `append json` and `insert json`:** `(1, 2)` became one nested array. Now each item is an entry.
- **A value inserted into itself:** it made a cycle and ended in a StackOverflowError. Now a copy is inserted.
- **Cost of that check:** inserting an array of 100 objects took 3.8 µs. Now it takes 42 ns, because the compiler knows
  which content cannot contain the target.
- **Parsed objects:** insertions into and deletions from objects of `FastJSONParser` were lost. Now they are done.
- **Stored objects:** each update of an object of a store ended in a ClassCastException. Now they can be updated and
  merged.
- **Updates in a loop:** reading the result could evaluate the query again on the changed data. Now it is evaluated
  once.

### Text and constructors

- **Character references:** `&#13;` in a string became a line feed. Now it stays a carriage return.
- **Character references in double quotes:** they stayed text. Now they are replaced as in single quotes.
- **Characters outside of the basic plane:** they were refused in names and constructors. Now they are accepted.
- **Full stops in names:** `<a.b/>` and `processing-instruction {"a.b"}` were refused. Now they are accepted; names in
  paths are unchanged.
- **Tabs and line feeds in attributes:** they were kept. Now they become blanks, as in XML.
- **Apostrophes in comments:** a new value with an apostrophe was refused, and one with `--` ended in an internal error.
  Now `--` and a trailing `-` are refused, with XQDY0072.
- **Printed comments:** they gained a blank at both ends. Now they are printed as they are.
- **Leading blanks of processing instructions:** they were kept. Now they are removed.
- **Empty strings in comments, texts and instructions:** their separating blank was lost. Now it is kept.
- **Empty text nodes:** `<a>{""}</a>` had a child. Now it has none.
- **Names from strings:** `element {"p:x"} {}` had no namespace, and `element {"p q"} {}` was accepted. Now the prefix
  is
  resolved, and bad names raise XQDY0074.
- **Attributes with a namespace and no prefix:** they were printed without their namespace. Now a prefix is declared.
- **Children without a namespace:** in an element with a default namespace they were printed without `xmlns=""`, and so
  changed their namespace. Now it is declared.
- **Attributes after other content, or twice:** they were accepted or raised an internal code. Now they raise XQTY0024,
  XQDY0025 or XQST0040.
- **Variables in `document {…}`:** they ended in a NullPointerException. Now they work.
- **Printed documents:** only the first child was printed. Now all are.
- **Objects, arrays and functions in an element:** they ended in a ClassCastException. Now they raise JNTY0011 or
  XQTY0105.
- **A constructed node as the name of an element:** it raised an internal error. Now its text is the name.

### XML updates

- **Several updates of attributes:** they were checked one by one, and an error could leave half of them applied. Now
  the
  final state is checked before anything is changed.
- **Replace and delete of one node:** the replacement was lost. Now it stays.

### Paths, functions, clauses and errors

- **Last step of a path:** an object ended in a ClassCastException, and an array was taken apart. Now both are returned.
- **Inline functions:** a function that left its scope lost its variables. Now it keeps them.
- **Calls of other items than functions:** `1(2)` raised an error without a code. Now it raises XPTY0004.
- **`try`:** errors of sequences and of FLWOR expressions were not caught. Now they are.
- **Second argument of aggregates after `group by`:** `sum($e, 'none')` ignored it. Now it is used.
- **`fn:sum` of an empty group:** after `group by`, or in a loop that became a join, it returned nothing. Now it is 0.
- **A second `for` clause:** the whole loop ended, without an error, at the first row without the field it reads (`for
  $o in … for $x in $o.b`). Now only that row is left out.
- **`order by`, `group by` and `count` of an expression directly after `return`:** they ran over all rows of the outer
  loop. Now they run once per outer row, as they did with parentheses.
- **`let $x := for … group by …`:** the variables of the outer loop were joined too, so that values came back several
  times. Now they keep their value.
- **`let $x := for … for …` or with a join inside:** if the inner loops had no result for an outer row, the row was lost
  or came back several times. Now each outer row appears once, with an empty `$x`.
- **`group by` followed by a join or a second `group by`:** grouped variables had only their first value there
  (`fn:sum($b)` gave 5 instead of 22). Now they have all values.
- **`where` after `count $c`:** the condition was evaluated first, so that `$c` numbered only the remaining rows. Now
  `$c` is the number of the row before the condition.
- **Queries with many variables in nested loops:** some failed with `IllegalArgumentException: Comparison method
  violates its general contract!`. Now they are compiled.
- **Two or more joins in nested loops, or a join after `count` or `group by`:** some queries used the rows of an earlier
  outer row, or numbered the wrong rows. Now each outer row has its own.
- **`..` from the root element:** it found nothing. Now it finds the document node.
- **`<<` and `>>` with an ancestor or an attribute:** the answer was always false. Now it follows document order.
- **`preceding`, `following` and `preceding-sibling`:** nodes beside the root element were missing. From an attribute,
  `following` left out the content of its element, and `preceding` returned nodes that come later. Now they are those of
  XPath.
- **Paths with several steps:** some returned a node twice or in the wrong order, for example `/*/following-sibling::*`.
  Now each node comes once, in document order. Nodes are sorted only if they are not in order;
  `spec/PATH-document-order.md` says when that is known without a look at them.
- **A `let` whose expression starts with another `let` with a loop:** rows were lost or repeated. Now the number of rows
  stays.
- **Nodes with many children**: an append, a delete, a replacement and `preceding-sibling` no longer walk over all
  siblings. No answer changes; 30,000 children take 2 ms instead of 7.3 s.
- **Many adjacent texts** in a constructor or after an update are joined once. No answer changes; 100,000 texts took
  7.3 s before.
- **Work of paths:** nodes that are in order already are no longer sorted, also after `//`. No answer changes. Most
  paths ask
  a store for fewer comparisons.
- **`where` after `satisfies` and in `catch`:** it raised an internal error. Now it works.
- **`allowing empty` with filters:** it raised an internal error. Now it works.
- **Endless recursion and too deep nesting:** they ended in a StackOverflowError. Now they raise bit:BIDY0006, which
  `try` can catch.
- **`last()` without a context item:** it raised an internal code. Now it raises XPDY0002.
- **Window clauses:** they ended in an IllegalStateException or a syntax error. They are not implemented, and raise
  bit:BIDY0005 now.
- **Incomplete queries:** the message was `null` or that of a Java exception. Now it says what is missing and where.

## Answers that change

An `Exception` is an internal exception of Java. A result that starts with capital letters and four digits is the code
of an error. In the updates `$d` is changed, and the result is `$d` after the query.

### Comparisons and truth values

| Query | Before | Now |
|---|---|---|
| `false() lt true()` | `XPST0003` | `true` |
| `for $x in (true(), false()) order by $x return $x` | `true false` | `false true` |
| `xs:dayTimeDuration('-P2D') lt xs:dayTimeDuration('-P1D')` | `false` | `true` |
| `xs:double('NaN') eq xs:double('NaN')` | `true` | `false` |
| `-0.0e0 eq 0.0e0` | `false` | `true` |
| `if (0.5) then 1 else 2` | `2` | `1` |
| `if (xs:double('INF')) then 1 else 2` | `2` | `1` |
| `true() eq false()` | `XPST0003` | `false` |
| `5 and true()` | `5` | `true` |
| `null eq null` | `XPST0003` | `true` |
| `<a/> = null` | `XPDY0002` | `false` |
| `<a>x</a> = xs:QName('x')` | Exception | `XPTY0004` |
| `xs:date('2020-01-01') eq null` | `XPDY0002` | `false` |

### Numbers

| Query | Before | Now |
|---|---|---|
| `1.0e10` | `1.0E1` | `1.0E10` |
| `xs:double('1d')` | `1` | `FORG0001` |
| `'Infinity' castable as xs:double` | `true` | `false` |
| `number('0x1p3')` | `8` | `NaN` |
| `xs:integer('+-1')` | `-1` | `FORG0001` |
| `xs:integer('٣')` | `3` | `FORG0001` |
| `-7 idiv 2e0` | `-4` | `-3` |
| `7 idiv 0e0` | `INF` | `FOAR0001` |
| `xs:double('NaN') idiv 1` | Exception | `FOAR0002` |
| `round-half-to-even(25, -1)` | `25` | `20` |
| `round-half-to-even(150, -2)` | `150` | `200` |
| `round-half-to-even(1.15e0, 1)` | `1.2` | `1.1` |
| `-4e9 idiv 1` | `-2147483648` | `-4000000000` |
| `9223372036854775807e0 idiv 1` | `9223372036854776000` | `9223372036854775808` |
| `1.5e20` | `1.5E2` | `1.5E20` |

### Dates, times and durations

| Query | Before | Now |
|---|---|---|
| `xs:date('2020-01-01') eq xs:date('2020-01-01Z')` | `false` | `true` |
| `xs:date('2020-01-01') lt xs:date('2020-01-01Z')` | `true` | `false` |
| `xs:time('24:00:00')` | `24:00:00` | `00:00:00` |
| `xs:time('24:00:01')` | `24:00:01` | `FORG0001` |
| `xs:date('2020-01-01') - xs:date('2020-01-01+01:00')` | `-P-1D` | `PT1H` |
| `xs:date('2000-10-15-05:00') - xs:date('2000-10-10+02:00')` | `P6D` | `P5DT7H` |
| `max((xs:dateTime('2020-01-01T00:00:00'), xs:dateTime('2021-01-01T00:00:00')))` | `FORG0006` | `2021-01-01T00:00:00` |
| `distinct-values((xs:date('2020-01-01'), xs:date('2020-01-01')))` | Exception | `2020-01-01` |
| `count(distinct-values((xs:time('12:00:00Z'), xs:time('13:00:00+01:00'))))` | Exception | `1` |
| `index-of(xs:duration('P1Y'), xs:yearMonthDuration('P12M'))` | nothing | `1` |
| `xs:date('99999999999-01-01')` | Exception | `FORG0001` |
| `xs:duration('P99999999999D')` | Exception | `FORG0001` |
| `xs:date('32767-12-31') + xs:dayTimeDuration('P1D')` | `-32768-01-01` | `FODT0001` |
| `xs:dayTimeDuration('P1D') * 0.5` | `P1D` | `PT12H` |
| `xs:dayTimeDuration('PT1M') div 4` | `PT0S` | `PT15S` |
| `avg((xs:dayTimeDuration('P1D'), xs:dayTimeDuration('P2D')))` | `P2D` | `P1DT12H` |
| `-xs:dayTimeDuration('P1D') div xs:dayTimeDuration('P1D')` | `XPTY0004` | `-1` |
| `2 * xs:dayTimeDuration('P1D')` | `XPTY0004` | `P2D` |
| `xs:dayTimeDuration('P1D') + xs:date('2020-01-01')` | `XPTY0004` | `2020-01-02` |
| `xs:date('2020-01-01') + xs:date('2020-01-01')` | `PT0S` | `XPTY0004` |
| `xs:dayTimeDuration('P1D') * xs:double('NaN')` | `FOCA0004` | `FOCA0005` |
| `xs:duration('P0M')` | `P0M` | `PT0S` |

### Casts and types

| Query | Before | Now |
|---|---|---|
| `xs:int(null)` | `BIDY0001` | `XPTY0004` |
| `xs:token(null)` | `BIDY0001` | `null` |
| `xs:QName(1)` | `1` | `XPTY0004` |
| `xs:QName('1a')` | `1a` | `FORG0001` |
| `xs:NCName('a:b')` | `a:b` | `FORG0001` |
| `xs:NMTOKEN('a b') instance of xs:NMTOKEN` | `true` | `FORG0001` |
| `'nope:a' cast as xs:QName` | `XQDY0074` | `FONS0004` |
| `xs:token('  a   b ')` | `  a   b ` | `a b` |
| `(1, 'a' + 1) instance of xs:integer*` | `false` | `XPTY0004` |
| `(1 + 'a') treat as xs:integer` | `XPDY0050` | `XPTY0004` |
| `function($x) { $x } instance of function(*)` | `BIDY0001` | `true` |
| `for $i as xs:integer in (1, 2) return $i` | `XPST0008` | `1 2` |
| `let $i as xs:integer := 'a' return $i` | `XPST0008` | `XPTY0004` |
| `error(())` | `XPTY0004` | `FOER0000` |
| `string([1])` | Exception | `JNTY0024` |
| `string({"a":1})` | Exception | `JNTY0024` |
| `string(function($x) { $x })` | Exception | `FOTY0014` |
| `xs:QName('')` | nothing | `FORG0001` |

### Functions, errors and clauses

| Query | Before | Now |
|---|---|---|
| `let $f := (let $y := 5 return function($x) { $x + $y }) return $f(1)` | `FOTY0012` | `6` |
| `1(2)` | `ERR  ` | `XPTY0004` |
| `[1,2](())` | Exception | `XPTY0004` |
| `[1,2](4294967296)` | `1` | `FORG0006` |
| `try { for $i in (1, 2) return $i + 'a' } catch * { 'caught' }` | `XPTY0004` | `caught` |
| `for $a in (1,2,3) let $b := for $c in (2,3,3) where $c eq $a return $c return fn:sum($b)` | `2 6` | `0 2 6` |
| `for $o in ({"b":1},{"a":2},{"b":3}) for $x in $o.b return $x` | `1` | `1 3` |
| `for $a in (2,1) return for $b in (1,2) order by $b return $a*10+$b` | `21 11 22 12` | `21 22 11 12` |
| `for $a in (5,6) return for $b in (1,1,2) group by $b return $a` | `5 5 6 6 5 6` | `5 5 6 6` |
| `for $a in (2,1) return for $b in (1,2) count $c return $c` | `1 2 3 4` | `1 2 1 2` |
| `for $a in (5,6) let $x := for $b in (1,1,2) group by $b return $a return fn:count($x)` | `3 3` | `2 2` |
| `for $a in (4,2,1) let $x := for $b in (1,1,1,'a') group by $b return fn:min($b) return $a` | `4 4 4 2 2 2 1 1 1` | `4 2 1` |
| `for $a in (1,2) let $x := for $b in (1,3) where $b = $a for $c in (1,5) where $c = $a return $c return $a` | `1` | `1 2` |
| `for $a in (4,3) let $x := for $b in (1,2) for $c in () return $b return $a` | `4 4 3 3` | `4 3` |
| `for $a in (1,1) for $b in (5,6) let $g := 1 group by $g for $c in (1,2) where $g = $c return (fn:sum($b), fn:count($b))` | `5 1` | `22 4` |
| `for $a in (1,2,3) let $g := $a mod 2 let $h := 1 group by $g, $h group by $h return fn:count($a)` | `2` | `3` |
| `for $a in (2,1) count $c where $a eq 1 return $c` | `1` | `2` |
| `for $a in 1 let $x := for $c at $p in (2,1) for $e in (0,1) where $e < $a for $d in 2 where $p != $d and $p = $d return 5 return [$x]` | `[5]` | `[]` |
| `for $a in (0,1) let $x := 1 count $n for $d in $x where $d eq $n and $d = $a return $d` | `1` | nothing |
| `count(document {<a/>}/a/..)` | `0` | `1` |
| `let $r := <r i='1'><a/></r> return ($r << $r/a, $r/@i << $r/a)` | `false false` | `true true` |
| `count(document {<!--c-->,<a/>}/a/preceding::node())` | `0` | `1` |
| `count(<r><a i='1'><b/></a><c/></r>/a/@i/following::node())` | `1` | `2` |
| `count(<r><a i='1'><b/></a><c/></r>/a/@i/preceding::node())` | `2` | `0` |
| `count(<r><a i='1'><b/></a><c/></r>/a/@i/preceding-sibling::node())` | `1` | `0` |
| `<r><a/><b/><c/></r>/*/following-sibling::*/name()` | `b c c` | `b c` |
| `let $r := <r><a><b><x/><y/></b><z/></a></r> return ($r,$r/a)/*/*/name()` | `b z x y` | `b x y z` |
| `<r><a><c/></a><b/></r>/a/c/ancestor::*/*/name()` | `a b c` | `a c b` |
| `for $a in 1 let $x := let $y := for $b in () return $b return $a return $x` | nothing | `1` |
| `for $a in 1 let $x := let $y := for $b in (5,6) return $b return $a return $x` | `1 1` | `1` |
| `last()` | `BIDY0001` | `XPDY0002` |
| `for tumbling window $w in (1, 2, 3) start when true() return count($w)` | `XPST0003` | `BIDY0005` |
| `typeswitch ({}.a) case xs:integer return 1 default return 2` | Exception | `2` |
| `jn:keys({}.a)` | Exception | nothing |
| `reverse([1, 2])` | Exception | `[1,2]` |
| `<a/>/{"a":1}` | Exception | `{"a":1}` |
| `<a/>/[1]` | `1` | `[1]` |
| `function($x) { $x } instance of function(*)` | `BIDY0001` | `true` |
| `function($x) { $x }` | `BIDY0005` | `SENR0001` |
| `try { 1 + 'a' } catch err:XPTY0004 { for $i in (1,2) where $i eq 2 return $i }` | `BIDY0001` | `2` |
| `declare function local:f($x) { local:f($x + 1) + 1 }; local:f(1)` | StackOverflowError | `BIDY0006` |
| `for $v in (1,2) let $g := 1 let $e := () group by $g return fn:sum($e, 'none')` | nothing | `none` |
| `for $v in (1,2) let $g := 1 group by $g return fn:max($v, 'u')` | `2` | `FOCH0002` |
| `for $a allowing empty in (for $v in (1,2) where $v eq 2 return $v) return $a` | `BIDY0001` | `2` |
| `some $x in (1,2) satisfies (for $v in (1,2) where $v eq $x return $v)` | `BIDY0001` | `true` |

### JSON

| Query | Before | Now |
|---|---|---|
| `{true: 1}` | Exception | `{"true":1}` |
| `{1: 1}` | Exception | `{"1":1}` |
| `{"a":1,"b":2,"c":3}{2}` | `{"a":3}` | `{"c":3}` |
| `{"a":1}{"a","a"}` | `{"a":1,"a":1}` | `{"a":1}` |
| `{ {}.a : 1 }` | Exception | `XPTY0004` |
| `{"a":1}(1)` | Exception | `FORG0006` |
| `[xs:double('INF')]` | `[INF]` | `SERE0020` |
| `"&lt;"` | `&lt;` | `<` |
| `[1,2,3,4,5][::-2]` | `FORG0006` | `[5,3,1]` |
| `[1,2][5::-1]` | `FORG0006` | `[2,1]` |
| `[1,2,3][-4::2]` | `[2]` | `[1,3]` |
| `[1,2,3][::0]` | never ends | `FORG0006` |
| `"a&#13;b" eq 'a&#13;b'` | `false` | `true` |
| `string-length("&#13;")` | `5` | `1` |

### JSON updates

| `$d` | Update | Before | Now |
|---|---|---|---|
| `{"a":1}` | `delete json $d.b` | `{"a":1}` | `JNUP0016` |
| `{"a":[1]}` | `delete json $d.a[]` | Exception | `JNUP0007` |
| `{"a":[1]}` | `replace json value of $d.a[] with 2` | Exception | `JNUP0007` |
| `{"a":1}` | `delete json $d.a.b` | `XUTY0007` | `JNUP0008` |
| `{"a":1}` | `replace json value of $d.a.b with 2` | `XUTY0008` | `JNUP0008` |
| `{"a":1}` | `replace json value of $d.b with 2` | `{"a":1}` | `JNUP0016` |
| `[1,2]` | `delete json $d["a"]` | Exception | `JNUP0007` |
| `{"a":1}` | `(replace json value of $d.a with 2, replace json value of $d.a with 3)` | `{"a":3}` | `JNUP0009` |
| `{"a":1,"b":2}` | `(rename json $d.a as "x", rename json $d.b as "y")` | `XUDY0015` | `{"x":1,"y":2}` |
| `{"a":1}` | `(rename json $d.a as "x", rename json $d.a as "y")` | `XUDY0015` | `JNUP0010` |
| `{"a":1}` | `(delete json $d.a, insert json {"a":2} into $d)` | error without a code | `{"a":2}` |
| `{"a":1,"b":2}` | `(rename json $d.a as "b", rename json $d.b as "a")` | `XUDY0015` | `{"b":1,"a":2}` |
| `{"a":1}` | `(rename json $d.a as "x", delete json $d.a)` | `{"x":1}` | `{}` |
| `{}` | `(insert json {"a":1} into $d, insert json {"a":2} into $d)` | error without a code | `JNUP0005` |
| `[0]` | `append json (1, 2) into $d` | `[0,[1,2]]` | `[0,1,2]` |
| `[0]` | `append json () into $d` | `[0,null]` | `[0]` |
| `[0]` | `(insert json 1 into $d at position 0, insert json 2 into $d at position 0)` | `[2,1,0]` | `[1,2,0]` |
| `[0]` | `insert json 1 into $d at position -1` | `[0,1]` | `JNUP0016` |
| `[1,2,3]` | `(delete json $d[0], delete json $d[0])` | `[3]` | `[2,3]` |
| `[1,2,3]` | `(delete json $d[0], delete json $d[1])` | `[2]` | `[3]` |
| `[1]` | `append json $d into $d` | StackOverflowError | `[1,[1]]` |
| `[1]` | `append json [$d] into $d` | StackOverflowError | `[1,[[1]]]` |
| `{"a":1}` | `append json 1 into $d.a` | `XUTY0005` | `JNUP0008` |

### XML text and constructors

| Query | Before | Now |
|---|---|---|
| `<a>{"x&#13;y"}</a>` | `<a>x&amp;#13;y</a>` | `<a>x&#xD;y</a>` |
| `<𐐀/>` | `XPST0003` | `<𐐀/>` |
| `<a b="x&#9;y"/>` | `<a b="x&#x9;y"/>` | `<a b="x y"/>` |
| `count(<a>{""}</a>/node())` | `1` | `0` |
| `deep-equal(<a>{""}</a>, <a/>)` | `false` | `true` |
| `comment {"x", "", "y"}` | `<!-- x y -->` | `<!--x  y-->` |
| `comment {"it's"}` | `<!-- it's -->` | `<!--it's-->` |
| `comment {"-", ""}` | `XQDY0072` | `<!--- -->` |
| `count(text {()})` | `1` | `0` |
| `processing-instruction p {"   x"}` | `<?p    x?>` | `<?p x?>` |
| `<!--c-->` | `<!-- c -->` | `<!--c-->` |
| `<a>x{attribute b {1}}</a>` | `<a b="1">x</a>` | `XQTY0024` |
| `<a b="1" b="2"/>` | `BIDY0200` | `XQST0040` |
| `<a b="1">{attribute b {2}}</a>` | `BIDY0200` | `XQDY0025` |
| `document {attribute b {1}}` | `BIDY0200` | `XPTY0004` |
| `let $x := 5 return document { $x }` | Exception | `5` |
| `document { <a/>, comment {"c"} }` | `<a/>` | `<a/><!--c-->` |
| `element {QName("u","e")} {<c/>}` | `<e xmlns="u"><c/></e>` | `<e xmlns="u"><c xmlns=""/></e>` |
| `element {"p q"} {}` | `<p q/>` | `XQDY0074` |
| `element {<a>b</a>} {0}` | `BIDY0001` | `<b>0</b>` |
| `attribute {"xmlns"} {1}` | `SENR0001` | `XQDY0044` |
| `declare namespace p = "u"; element {"p:x"} {}` | `<p:x/>` | `<p:x xmlns:p="u"/>` |
| `<x>{attribute {QName("u","a")} {1}}</x>` | `<x a="1"/>` | `<x xmlns:ns0="u" ns0:a="1"/>` |
| `<a.b/>` | `XPST0003` | `<a.b/>` |
| `processing-instruction {"a.b"} {"x"}` | `XQDY0041` | `<?a.b x?>` |
| `<a>{[1]}</a>` | Exception | `JNTY0011` |
| `<a>{function($x) { $x }}</a>` | Exception | `XQTY0105` |
| `<a>{ {"a":1} }</a>` | Exception | `JNTY0011` |

### XML updates

| `$d` | Update | Before | Now |
|---|---|---|---|
| `<a b="1"/>` | `(delete node $d/@b, insert node attribute b {2} into $d)` | `BIDY0200` | `<a b="2"/>` |
| `<a b="1" c="2"/>` | `rename node $d/@b as "c"` | `<a c="1" c="2"/>` | `XUDY0021` |
| `<a><b/></a>` | `(replace node $d/b with <c/>, delete node $d/b)` | `<a/>` | `<a><c xmlns=""/></a>` |
| `<a><!--c--></a>` | `replace value of node $d/comment() with "it's"` | `<a><!-- it's --></a>` | `<a><!--it's--></a>` |
| `<a><!--c--></a>` | `replace value of node $d/comment() with "a--b"` | `BIDY0200` | `XQDY0072` |
| `<a xmlns:p="u"/>` | `insert node attribute {QName("v","p:x")} {1} into $d` | `<a xmlns:p_1="v" xmlns:p="u" p_1:x="1"/>` | `XUDY0023` |
| `<a/>` | `insert node (<b/>, attribute c {1}) into $d` | `XQTY0024` | `XUTY0004` |
| `<a/>` | `rename node $d as QName("u","b")` | `<b/>` | `<b xmlns="u"/>` |

More answers that change, for which a query shows too little:

- `current-dateTime()`, `current-date()`, `current-time()`, `implicit-timezone()` and the functions `adjust-…-to-timezone`
  with one argument use UTC instead of the timezone of the machine.
- Error codes: updates of attributes raise XUDY0021, XUDY0023 and XUDY0024 instead of BIDY0200, and nothing is changed
  then. A factor NaN of a duration raises FOCA0005.
- The output of a document has all of its children.
- Several inserts at one position of an array keep the order of the query.

### Final integration regressions

These cases were reproduced against the repaired branch at `a03f4d4a` before the final fixes.

| Input | Before final fix | Now | Rule |
|---|---|---|---|
| Serialize an array containing a stored `1E+1000000000` | OutOfMemoryError (64 MiB JVM) | `[1E+1000000000]` | Serialization 3.1 §9 permits exponent notation |
| `xs:dateTime('32767-12-31T24:00:00')` | `-32768-01-01T00:00:00` | `FORG0001` | XSD 1.1 §3.3.7.2 maps midnight to the next day, which exceeds the supported year |
| `xs:dateTime('2020-01-01T00:00:00+14:01')` | `2020-01-01T00:00:00+14:01` | `FORG0001` | XSD 1.1 §3.3.7.2–§3.3.14.2 bounds offsets to ±14:00 |

## For stores such as SirixDB

- `AbstractTimeInstant.LOCAL_TIMEZONE` is removed. A query context that overrides `getImplicitTimezone` has to return UTC.
- `UpdateList.apply` checks the attributes and copies JSON content that the query changes. A store that applies the
  updates itself has to do both.
- The constructor of `InsertJson` takes an expression for the position.
- `equals` and `hashCode` of stored objects and arrays have to tell the nodes apart, because updates are grouped by them.
- Number classes of a store have to treat both zeros as equal and give them one hash code.
- `atomicCode()` of all three types of durations is `DUR_CODE`.

## Not changed

- `'x' eq 3` is false and raises no error, and `{a: 1}` reads `a` as a path. Both are decided separately.
- Backslashes in double quotes, the empty sequence inside of a value, `replace json value of` with a sequence, and
  `xml:id` are as they were.
