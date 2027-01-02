# Bug: comments were printed with two more blanks

- Fix / issue: the commit that adds this file
- Symptom: `<e><!--c--></e>` was printed as `<e><!-- c --></e>`. Each time a document was written and read again, its
  comments grew by two blanks.
- Specification: XSLT and XQuery Serialization 3.1 §5: the output, read again, gives the same document.
- Trigger: any comment
- Root cause: the printer wrote `<!-- ` and ` -->`.
- Why tests missed it: no test compared the text of a printed comment.
- Regression test: `NodeContentTest.commentsArePrintedAsTheyAre`; all 5 cases failed before the change and pass after it
- Lesson: print each kind of node and compare the text ([Lessons](../LESSONS.md)).
