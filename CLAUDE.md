# Notes for Claude

## GitHub token with more rights

The environment variable `GH_TOKEN_FOURTEEN_AI` holds a GitHub token with all rights on the
repositories of the organization FOURTEEN-AI, more than the default `GH_TOKEN` of the session, for
example for GitHub Pages and repository settings. Use it for tasks the default token cannot do,
and only for them, by setting it for the one command:

```sh
GH_TOKEN="$GH_TOKEN_FOURTEEN_AI" gh api repos/FOURTEEN-AI/harness/pages
```

Never print the token, write it into a file or a commit, or pass it to anything but `gh`. Use the
default `GH_TOKEN` for everything it can do (push, pull requests, reading).

## Harness Wheel

Commit the source (`docs/Harness Wheel.html`) on `main` only, never edit `gh-pages` by hand, and push
only when asked: a push to `main` also starts the deploy to Fly. The skill `harness-wheel` has the rest.

## Harness integrity

A change of a file of the gates (CI workflows, hooks, policies, build and lint configuration,
thresholds, baselines; `.github/harness-integrity.sh --list` prints them) needs
`Harness-Change: <reason>` in a commit message. Never write a declaration to get green: change a gate
only when the task needs it, and name the real reason. The skills `eventstorming-model` (model, domain,
application) and `new-check` (a new check) have the details.

A change of the database schema that can break the running version needs `Schema-Change: <reason>`: an
applied migration that is edited, deleted or renamed (a fix is a new migration), or a line removed or
changed in the schema snapshot `src/test/resources/schema/schema.txt`. Added migrations and added lines
need none.
