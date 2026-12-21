---
name: required-checks
description: Add, remove or rename a required status check of the branch protection of main. Use when a CI job is added, removed or renamed, when the issue "Infrastructure drift" reports "required checks of main are now ...", or when the user wants to change which checks must pass before a merge.
---

# Required checks of main

The source of truth is the list `checks` in `infra/github.sh`, not the GitHub settings. The Infra
workflow (`infra.yml`, nightly and on every push to `main` that touches `infra/**`) resets the
branch protection to that list and reports each reset in the issue "Infrastructure drift". A change
made by hand in GitHub lasts until the next run.

## Steps

1. **Check the name.** A required check must be named exactly like the job in the workflow
   (`jobs.<id>.name`, or the id if there is no name). A name that never reports blocks every pull
   request. Look at a recent run of a pull request (`gh pr checks`) to see the real names.
2. **Edit the list** `checks='[...]'` in `infra/github.sh`. Keep it sorted alphabetically: the
   script compares it with `jq 'sort'`.
3. **Edit the test** `infra/test/run.sh`: the same list is in
   `t_github_changes_nothing_when_the_checks_are_right`. Adjust the other `t_github_*` test if it
   relies on the removed or added name.
4. Run `infra/test/run.sh`.
5. **Commit on a branch** and open a pull request. Do not push to `main`: that starts the deploy to
   Fly (`ci.yml`). The push of the merge starts `infra.yml`, which finds nothing to change and
   closes the issue "Infrastructure drift" itself.
6. **If a new check is added in the same change**, it goes into the list in the commit that adds the
   job (the comment in `infra/github.sh` says so), or the job is not required.

## Do not

- Change the setting in GitHub by hand and leave the script alone: the next run undoes it.
- Close the issue "Infrastructure drift" by hand: the workflow closes it when a run finds nothing
  to do.
- Use the admin token (`GH_TOKEN_FOURTEEN_AI`) to set the checks directly. `infra.yml` does it with
  its own token, and the script is the record of why.

## Harness integrity

`infra/github.sh` and `infra/test/run.sh` are not in the protected list of
`.github/harness-integrity.sh` (`--list` prints it), so this change needs no `Harness-Change:` line.
If a change also touches `infra.yml` or another protected file, it does, with the real reason.
