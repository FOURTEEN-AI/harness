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
