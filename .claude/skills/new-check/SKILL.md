---
name: new-check
description: Add a new check to the harness (a CI job, a hook step, a lint or policy rule, a threshold, a baseline, a glossary that a check reads). Use whenever a change adds a check or the files that configure one.
---

# A new check of the harness

A new check puts the files that configure it (rules, glossaries, thresholds, the test that reads
them) into `protected` in `.github/harness-integrity.sh`, in the same commit, and a file of it into
the list in `.github/harness-integrity.test.sh`.

Nothing enforces this: without the entry, a change that loosens the check is silent. So check both
lists before you commit, and compare with `.github/harness-integrity.sh --list`.

The commit that adds the files needs `Harness-Change: <reason>` like every change of a protected
file. If the check is also a required status check of `main`, use the skill `required-checks`; if it
belongs on the Harness Wheel, use `harness-wheel`.
