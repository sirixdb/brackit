# Bug: the mutation lane failed for each large change

- Fix / issue: the commit that adds this file
- Symptom: `pr_mutation.py run --blocking` ended with exit code 1 although the analysis was complete. The summary listed
  68 changed sources without a selected test
- Specification: `spec/CONV-conventions.md`, CONV-202: a changed source without a test is incomplete analysis
- Trigger: a change whose sources need more than 60 test classes
- Root cause: the limit was set to keep the coverage phase short, without a measurement. The coverage of 60 test classes
  takes 39 seconds and that of 114 takes 70; the mutants take the time, and their number is bounded by sampling
- Repair: the limit is 120 test classes, and CI gives the analysis 50 instead of 20 minutes. Four sources got an
  association with the tests of their behaviour. No class and no mutant is left out, and no disposition was added
- Cost: the run over 138 changed sources takes 27 minutes. A change that stays below the limits takes as long as before
- The two mutants that survived in the complete run showed code without an effect, which is removed: an estimate of the
  size of an array slice, now exact, and a second sort key of the updates of an array, whose order was given already
- Why tests missed it: the tests of the script checked that a source over the limit is reported, not what the limit costs
- Regression test: `test_scope_caps_stay_small_enough_to_collect_baseline_coverage` and the two tests of the module limit
  in `test_pr_mutation.py`; the run over this branch itself
- Lesson: measure each phase before a limit is set for it ([Lessons](../LESSONS.md)).
