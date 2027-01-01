# Bug: each JSON insert searched its content

- Fix / issue: the commit that adds this file
- Symptom: inserting an array of 100 objects took 3.8 µs instead of 35 ns
- Requirement: an insertion costs no more than it did before content that contains its own target was copied
  ([Write-up](json-inserted-into-itself.md))
- Trigger: each `insert json`, `append json` and `replace json value of` with an object or array as its content
- Root cause: the content was searched for the objects and arrays that the query changes, to copy it in that case
- The first idea, a value that was built in this query and never stored in another container, is not enough:
  `let $a := [] return append json [$a] into $a` inserts a value that the query has just built and that contains the
  target. That the target was never stored would need a mark on each value that a constructor or the parser stores, on
  the path that runs per row.
- Repair: the compiler marks the updates whose content cannot contain a target, and these are not searched
    - The rule: the value of an expression can only contain what the expressions inside of it create, and what the
      variables, functions and context item that it refers to give it. Content that refers to nothing from outside of
      the query cannot contain data that existed before, nor an object of the query that comes from none of its
      expressions.
    - It needs that nothing is updated before the query ends. So there are no marks if a `copy` expression has a JSON
      update, or if the query calls an updating function or a function item, imports a module or declares its context
      item.
    - Parameters of functions, and functions with a result of any type that are not in `fn`, are unknown: an update with
      one of them in its content is searched, and there are no marks if a target comes from one.
    - If all targets are items of a store there is no search either.
- Cost per insertion in ns, before the search, with the search of all content, and now:

  | Content | Before | Search | Now, marked | Now, searched |
  |---|---|---|---|---|
  | number | 39 | 36 | 39 | 37 |
  | object of 2 fields | 24 | 41 | 29 | 42 |
  | array of 100 numbers | 28 | 423 | 35 | 420 |
  | array of 100 objects | 35 | 3790 | 42 | 3700 |

- Left: content with a value from the data itself, such as `append json {"id": $d.id} into $d.list`, is searched. The
  value can be the object that the target is in. `string($d.id)` and other atomic values are not searched.
- Regression test: `UnrelatedContentTest`. Its property test compares 5,000 random queries with and without the marks.
  An assertion compares each mark with the full search, in this test and in all others. The random queries found that
  `jn:parse` declared a document node as its result, which the rule had trusted; another test compares the results of
  the built-in functions with their signatures.
- Lesson: move a check that protects a rare case to the compiler if the query text decides it, and keep the full check
  as an assertion ([Lessons](../LESSONS.md)).
