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

## Harness Coverage Wheel

The source is `docs/Harness Coverage Wheel.html`. It is published at
<https://fourteen-ai.github.io/harness/> from the `gh-pages` branch, which holds only `index.html`
(a copy of that file) and `.nojekyll`. `pages.yml` copies the source to `index.html` on `gh-pages` when a push to `main` changes it, so
only commit the source on `main`; do not edit `gh-pages` by hand. A push to `main` also starts the
deploy to Fly (`ci.yml`), so push it only when asked.

## EventStorming model

`eventstorming/<context>.yaml` is the specification of a bounded context, and the build checks that
the code says the same. Before you change the model, the domain or the application, read
`eventstorming/README.md`: the naming rule, the conventions, and the loop with the gate
(`./gradlew test --tests '*EventStormingGate*'`). Fix what a finding says; never weaken the gate or
the model to make it pass.

## Harness integrity

`.github/harness-integrity.sh` compares the files of the gates (CI workflows, hooks, policies, build
and lint configuration, thresholds, baselines; the list is in the script, `--list` prints it) with
`origin/main`. Every change of such a file, an added line too, needs `Harness-Change: <reason>` in the
message of a commit of the branch; the review checks the reasons. Never write a declaration to get
green: change a gate only when the task needs it, and name the real reason. Exceptions
(`.github/fossa-accepted.tsv`, `.trivyignore`, ignore entries in the configuration) stay possible and
need a declaration like every other change.

A new check puts the files that configure it (rules, glossaries, thresholds, the test that reads them)
into `protected` in `.github/harness-integrity.sh`, in the same commit, and a file of it into the list in
`.github/harness-integrity.test.sh`. Nothing enforces this: without the entry, a change that loosens
the check is silent.
