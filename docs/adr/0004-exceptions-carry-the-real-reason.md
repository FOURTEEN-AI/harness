# 0004: An exception to a gate carries its real reason

- **Status:** Proposed
- **Date:** 2026-12-22
- **Applies to:** every file that `.github/harness-integrity.sh --list` prints, the exception lists
  among them (`.trivyignore`, `.github/*.tsv`); migrations and the schema snapshot; every suppression
  in the code; the commit messages of the change

## Context

A gate must allow exceptions, or it blocks work that is right. Each exception asks for a reason:
`Harness-Change:` and `Schema-Change:` in a commit message, a comment at a suppression, an entry in an
exception list, `-- schema-diff:` in a migration. For the declarations, a gate checks only that some
text is there. An author who wants a green build, human or agent, can write anything.

## Decision

The reason says **what** changes for the gate and **why** the task needs it, and the diff bears it out.
A change that loosens a gate says that it does. No exception is made only to get green: when the gate
is right, the code changes.

## Violations

- A reason without content: "fix build", "needed for CI", "update config".
- A reason that is not true, or leaves something out: "refactoring" for a change that also lowers a
  threshold, skips a test or adds an exclusion.
- One declaration for two changes of gates that names only one of them.
- A suppression wider than its reason: a whole class or rule where one line or one finding is meant.
- An accepted vulnerability without the reason why it does no harm here.
- `Schema-Change:` for a change with which the running version no longer works.

## Allowed

- A loosened gate with an honest reason that fits the task. Whether it is worth it is for a human to
  judge afterwards; this record asks that the human can see it.
- A short reason, when the change is small: "a longer setup limit, no threshold changed".

## Gates

`.github/harness-integrity.sh` finds every change of a protected file and of the schema and asks for a
declaration. It does not judge the text, and one declaration passes for all findings of its kind on
the branch. It does not run for the pull requests of Dependabot.

## Consequences

The history says when and why each gate changed. Agents have a rule to point to when a gate is in
their way: stop and report, instead of declaring something.
