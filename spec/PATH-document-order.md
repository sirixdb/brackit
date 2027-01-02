# PATH — Document order of path expressions

Chapter status: **Draft for adoption.** What a path returns is decided by
[XQuery 3.1 §3.3.1.1](https://www.w3.org/TR/xquery-31/#id-path-operator): the nodes of every step, in document order,
each of them once. This chapter specifies when Brackit may leave out the work for it, and what that work may cost.

## Scope

The results of axis steps in `E1/axis::test[predicates]`, in any store that implements `Node`. A store may compare two
nodes by a walk through the tree or by reading an order key. The unit of cost is therefore one call of `Node.cmp` or
`Node.isAncestorOf`, not time.

## Terms

A sequence of nodes is

- **ordered** if it is in document order without duplicates,
- **separate** if it is ordered and none of its nodes is in the subtree of another one. The subtree of a node has the
  node, its attributes and its descendants with their attributes.

An empty sequence and a single node are both.

## Requirements

### PATH-101 — Rules that replace sorting

- **Level:** MUST
- **Status:** partial
- **Since:** 1.0
- **Code:** [`PathDDOElimination`](../src/main/java/io/brackit/query/compiler/optimizer/walker/PathDDOElimination.java), [`PathStepExpr`](../src/main/java/io/brackit/query/expr/PathStepExpr.java)
- **Verified by:** [`AxesTest`](../src/test/java/io/brackit/query/expr/AxesTest.java) (random paths against a list of all nodes), [`PathWorkTest`](../src/test/java/io/brackit/query/expr/PathWorkTest.java) (no comparison where a rule holds)
- **Evidence class:** code+test
- **Gap/note:** Partial until the mapped tests have passed in a default CI lane. Steps that are no axis steps have
  no rule; their results are always checked.

The results for the input nodes, one after the other, are the result of the step without any check if the input has the
property in the second column. The result is separate if the input has the property in the third column. A step whose
input does not have the property MUST be checked or sorted.

| Axis | The result is ordered if the input is | The result is separate if the input is |
|---|---|---|
| `self` | ordered | separate |
| `attribute` | ordered | ordered |
| `child` | separate | separate |
| `descendant`, `descendant-or-self` | separate | — |
| `following-sibling` | one node, or as PATH-102 says | the same |
| `parent`, `preceding-sibling` | one node | one node |
| `following`, `preceding`, `ancestor`, `ancestor-or-self` | one node | — |
| any other step | — | — |

Predicates select from the results for one input node and keep their order, so that they change nothing in the table.

**Why this is right.** In document order a subtree is an interval that begins with its root. Two subtrees are disjoint,
or one contains the other.

1. *One input node.* Each axis delivers its nodes in document order, the reverse axes too. Children, siblings and
   attributes of one node are not in each other's subtree.
2. *If `a` comes before `b` and `b` is not in the subtree of `a`, the whole subtree of `a` comes before the whole
   subtree of `b`.* The first interval ends before `b`, which begins the second one. For a separate input this holds for
   each pair of nodes. Children and descendants are in the subtree of their input node, so that the results are ordered.
   Children of one node are separate by 1, children of two nodes are in disjoint subtrees. Descendants are not separate:
   the children of a child are descendants too.
3. *`self` and `attribute`.* A subset of an ordered sequence is ordered, and a subset of a separate one is separate. The
   attributes of `a` come directly after `a` and before every other node that comes after `a`, also if that node is a
   child of `a`. An attribute has no subtree besides itself.
4. *`child` from an input that is only ordered is not ordered:* with `<a><b><x/></b><y/></a>`, the children of `a` and
   `b` are `b`, `y`, `x`. *`parent` from a separate input is not ordered:* the parents of `x` and `y` are `b` and `a`.
   Nodes with the same parent give it several times.

### PATH-102 — What is looked up at run time

- **Level:** MUST
- **Status:** partial
- **Since:** 1.0
- **Code:** [`PathStepExpr`](../src/main/java/io/brackit/query/expr/PathStepExpr.java), [`NodeRuns`](../src/main/java/io/brackit/query/expr/NodeRuns.java)
- **Verified by:** [`AxesTest`](../src/test/java/io/brackit/query/expr/AxesTest.java), [`PathWorkTest`](../src/test/java/io/brackit/query/expr/PathWorkTest.java), [`NodeRunsTest`](../src/test/java/io/brackit/query/expr/NodeRunsTest.java)
- **Evidence class:** code+test
- **Gap/note:** Partial until the mapped tests have passed in a default CI lane.

The properties of a path are known from the path before it, also if that is the value of a variable. Where they are not
known, neighbours decide, and only this work is allowed:

1. *The input is ordered, but perhaps not separate* (`child`, `descendant`, `descendant-or-self`). If an input node has
   results, one call of `isAncestorOf` tells whether the next input node is in its subtree. If not, the results are
   passed on as they come. Otherwise the results for the input nodes in this subtree are collected and ordered; those of
   `descendant` without predicates are found already. No call is made where the step before excludes nesting.
2. *`following-sibling` from several nodes.* The same with the subtree of the parent: all following siblings of `a` come
   before the next input node `b` if `b` is not in that subtree. If `b` is a child of this parent too, its following
   siblings are found already.
3. *Everything else*, such as `parent` from several nodes or a path that starts with a sequence of unknown order. The
   results are collected. The first result for an input node is compared with the last result before it, one call of
   `cmp`; results of a step that is no axis step are all compared. Only if one of these comparisons finds a violation,
   the ordered runs are merged.

**Why neighbours are enough.** Let `a`, `b`, `c` be in document order. If `c` is in the subtree of `a`, then `b` is too,
because a subtree is an interval. An ordered sequence is therefore separate if no node contains its direct successor,
and the first input node outside of a subtree ends the group of those inside.

### PATH-103 — Upper limit of the work

- **Level:** MUST
- **Status:** partial
- **Since:** 1.0
- **Code:** as PATH-102
- **Verified by:** [`PathWorkTest`](../src/test/java/io/brackit/query/expr/PathWorkTest.java), [`NodeRunsTest`](../src/test/java/io/brackit/query/expr/NodeRunsTest.java)
- **Evidence class:** code+test
- **Gap/note:** Partial until the mapped tests have passed in a default CI lane.

For `n` input nodes, a step MUST NOT make more than one call of `cmp` or `isAncestorOf` for each pair of neighbours as
long as it finds no violation, and none if PATH-101 decides it. One more call for each pair tells whether the nodes are
separate, if they were collected and the next step asks for it. Merging `r` runs of `n` results takes at most
`n * (log2(r) + 1)` calls in addition. A step reads the next input node before it returns the results for the one
before, and more of them only if they are in its subtree or point 3 of PATH-102 applies.

The result of a path that begins with `descendant` steps, with a reverse axis or with the value of another path is kept
while it is passed on, so that a second use does not search the tree again.
