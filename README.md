# harness

A harness of quality gates, security checks and infrastructure as code, around a small example
app: a notes app (write a note, see all notes, newest first, delete a note) behind one login.

- Stack: Spring Boot 4 (Java 25, Gradle) serves a React app (Vite, pnpm) from `frontend/`.
   PostgreSQL. Fly.io.
- Backend in onion rings under `de.fourteen.notes.notizen` (`domain`, `application`, `infrastructure`,
   `web`); dependencies point inwards only, `OnionArchitectureTest` checks it.
- [Domain model](docs/domain-model/): the classes of each context as a diagram, by building block of
   tactical DDD (jMolecules). Generated; look at its diff first when you review a pull request.
- [EventStorming](eventstorming/README.md): the specification of a bounded context as a YAML file that the
   build checks against the code. The [board](docs/eventstorming/Notizen.md) is generated from it.
- [Decisions](docs/adr/README.md): the architecture decision records, for what no gate can check in full.
- [Harness Wheel](https://fourteen-ai.github.io/harness/): which layers of the harness this project
   runs, and how. Published from the `gh-pages` branch; the source is
   [docs/Harness Wheel.html](docs/Harness%20Wheel.html).
- [Szenarien](https://fourteen-ai.github.io/harness/szenarien/): the JGiven report of the
   acceptance tests, published to `gh-pages` by the `Pages` workflow.

## Develop

Open the repository in the devcontainer (`.devcontainer/`). It brings Java, Node, pnpm, Docker,
GitHub CLI, flyctl and the tools of the checks (gitleaks, typos, Vale, Trivy, Conftest, lychee, Chromium, habit-hooks), and
sets up the git hooks in `.githooks/`. It also installs the [Runme](https://marketplace.visualstudio.com/items?itemName=stateful.runme)
extension: open this file with "Open With… → Runme" and run each block with its play button.

Build the frontend and the backend and run all tests and checks (needs Docker):

```sh
./gradlew build
```

Fix the formatting of Java (Spotless) and frontend (Prettier):

```sh
./gradlew format
```

Start the app on <http://localhost:8080> with a throwaway database, login dev/dev:

```sh
./gradlew bootTestRun
```

Production-like: the image from the `Dockerfile` with a Postgres next to it (each with its memory on Fly), on
<http://localhost:8080>, login dev/dev:

```sh
./gradlew bootJar && docker compose up --build
```

Optional: the frontend with hot reload on <http://localhost:5173>:

```sh
cd frontend && pnpm dev
```

## Checks

### In `./gradlew build`

| Check | What fails the build |
|-------|----------------------|
| PostgreSQL version | `PostgresVersionTest`: the image of the tests, `compose.yaml` and `infra/` is the one `FROM` line of `infra/postgres/Dockerfile`, and its major version is the one production is to run (`infra/postgres/production`). Dependabot proposes a new version in that Dockerfile; the pull request stays red until it sets `production` to the same major version. After the merge, `infra/reconcile.sh` upgrades production to it (`infra/postgres-upgrade.sh`: a new cluster, the database read-only for a minute or two, a check of the rows, the switch of `DATABASE_URL`, back to the old cluster when the app is not healthy). No other file names a Postgres image |
| PostgreSQL version on Fly | `.github/postgres-fly-image.sh` in the job `gradle`: the major version of `infra/postgres/production` exists as the image `flyio/postgres-flex:<major>` on Docker Hub. Fly publishes a new major version later than PostgreSQL; without the image the tests would pass and production would stay behind. A missing image fails; an answer that is neither found nor missing is asked again, three times at most, then fails. `.github/postgres-fly-image.test.sh` tests it against a fake `curl` |
| Tests | JUnit, the API against PostgreSQL (Testcontainers), JGiven acceptance tests (German Stufe and Szenario classes, `src/test/java/.../acceptance`), Cucumber scenarios of the browser (German Gherkin in `frontend/features`, run by Playwright in the `e2e` job; `frontend/cucumber/cucumber-to-jgiven.ts` converts their results so that the JGiven report shows both) |
| Formatting | Spotless (google-java-format, AOSP style) and Prettier; `./gradlew format` fixes both |
| Lint | Error Prone (errors in `src/main`, warnings in `src/test`), ESLint and knip for the frontend |
| Nulls and enums | NullAway: every package of `src/main` is `@NullMarked`, a value that may be null is `@Nullable`. A `switch` over an enum without a case for every value. `TypeSensorTest` proves that both still fail on snippets |
| Frontend types | `tsc` with `strict`, `noUncheckedIndexedAccess` and `exactOptionalPropertyTypes` |
| API types | `frontend/src/api.d.ts` is generated from the API and must match it. After an API change: `./gradlew test -x frontendBuild --tests '*OpenApiSpecTest'`, then `.github/api-types.sh write`, and commit the file |
| Domain types | `DomainTypesTest`: no `String`, number or boxed number as a field or in a public signature of the domain (wrap it: `Notiztext`, `NotizId`), and a class with a collection has no other field |
| Ubiquitous language | `UbiquitousLanguageTest`: every name of the production code (packages, classes, methods, fields, parameters) consists of words from a glossary. Domain terms are German, per bounded context with an explanation of each term (`src/test/resources/glossar/fachlich-<context>.txt`); technical terms are English (`technisch-en.txt`). Compositions of known terms are known. An English name for a domain term fails. A missing term is added with its explanation, never an inline exception |
| Prose | Vale on the English Markdown files (`.vale.ini`, own rules in `.vale/styles/Harness`): weasel words, wordy phrases, non-inclusive terms. `./gradlew proseLint` |
| UI prose | Vale on the German UI texts (`.vale-ui.ini`, rules in `.vale/styles/HarnessUi`): one word per thing (Notiz, Erinnerung), no English terms, no exclamation marks, `…` instead of three dots. `.github/ui-prose.sh` cuts the texts out of the components. `./gradlew uiProseLint` |
| Spelling | typos for English (`_typos.toml`), cspell with a German dictionary for the UI and the acceptance tests (`frontend/cspell.json`). A correct unknown word goes into the word list, not into an inline ignore |
| Markdown | markdownlint-cli2 (`.markdownlint.jsonc`) |
| Domain model | `DomainModelTest`: every class of the domain has a jMolecules building block (`@AggregateRoot`, `@ValueObject`, `@Repository` …), and `docs/domain-model/<context>.md` is the generated diagram. The pre-commit hook regenerates the files when the domain changes; by hand: `UPDATE_DOMAIN_MODEL=1 ./gradlew cleanTest test --tests '*DomainModelTest'` |
| EventStorming | `EventStormingGateTest`: for every context, `eventstorming/<Context>.yaml` and the code say the same, in both directions (elements, roles, payload, every edge by a signature or a call, invariant tests, dependencies). `EventStormingGateNegativeTest` breaks a second context in every way the gate must find. `BoardTest`: `docs/eventstorming/*.md` is generated from the YAML; the pre-commit hook regenerates it, by hand `UPDATE_EVENTSTORMING_BOARD=1 ./gradlew cleanTest test --tests '*BoardTest'` |
| Property tests | invariants are also checked as properties with [jqwik](https://jqwik.net) (its own JUnit Platform engine): in the `@Nested` class of the invariant, a `@Group` next to it, `@Property` methods say "for all inputs" (`@ForAll`, `@Provide`). Failures shrink to a small example; jqwik keeps it in `.jqwik-database` (git-ignored) and tries it first on the next run |
| Mutation tests | `./gradlew pitest` mutates the core of the hexagon (the `domain` and `application` packages of every context) with [PIT](https://pitest.org) and runs the fast tests without Spring (`invariants`, `usecases`, `acceptance`) against every mutant. All mutants must be killed (100 %); a survivor means a test does not say what the code does. The report is in `build/reports/pitest`. CI runs it after `build`. `./gradlew pitest -PpitestAll` runs all mutators as a hint only (`pitest-all-baseline.txt` holds the number of survivors at the last look) |
| Diagrams | every ```` ```mermaid ```` block must render (`.github/diagrams.sh`, needs Chrome; skipped locally without one, fails in CI) |

Fix the type, do not silence the check. A suppression (`@SuppressWarnings` for NullAway or Error
Prone, `@ts-expect-error`, `@ts-ignore`, `as any`) needs a comment with the real reason, and `Harness-Change: <reason>` in the commit message.

### In CI (`.github/workflows/ci.yml`)

A check runs in the pull request or on `main`, not in both. The job `proven` (`.github/proven.sh`) compares the Git
tree of `main` with the one of the merged pull request. When they are the same and its CI was green, `main` only
builds and signs the jar, checks the migrations and deploys. A direct push, or a pull request that was behind
`main` when it was merged, runs every check on `main`. CodeQL and the scans of FOSSA (`license-scan`,
`vulnerability-scan`) run in both: they keep the state of `main` in GitHub and in FOSSA. To run everything by hand: `gh workflow run ci.yml --ref main -f full=true`.

| Job | Required | What it does |
|-----|----------|--------------|
| `build` | yes | `./gradlew build`, the tests of the infra scripts against fakes (`infra/test/run.sh`), the link check offline (`.github/links.sh offline`) and its test |
| `smells` | yes | habit-hooks (`.github/smells.sh`) over the files a pull request changes: PMD for Java, ESLint and knip for the frontend. Enforced smells in production code fail it; findings in tests are suggestions in the summary. A change of the script or the configuration is a change of the harness (`harness-integrity`). Skipped for Dependabot |
| `secret-scan` | yes | gitleaks over every commit and over the description and comments of the pull request |
| `image-scan` | yes | builds the image from the jar and scans it with Trivy (`.github/image-scan.sh`): OS packages with a fixable HIGH or CRITICAL vulnerability, and the Dockerfile. Accepted findings go into `.trivyignore` with a reason and an expiry |
| `dast` | | OWASP ZAP attacks the running production image with a Postgres from the outside (`.github/dast.sh`): an active scan of every operation of the API description that the tests write, a passive scan of the page (headers, cookies), and a scan of the script of every page for DOM XSS in a browser (`.github/dast-pages.sh` lists the HTML files of the jar and fails for a page it cannot list, such as the routes of a router). The three run at the same time. Every finding fails unless `.github/zap-rules.tsv` ignores its rule with a reason. The reports are an artifact. Locally: `./gradlew bootJar test`, then `.github/dast.sh` (needs Docker). `.github/dast.test.sh` tests the scan itself (an ignored rule passes, every other finding still fails, a page with a DOM XSS hole is found); CI runs it only when the scan, its rules, `compose.yaml`, the `Dockerfile` or `SecurityConfiguration` changed |
| `iast` | yes | the Java agent of Datadog watches the running application from the inside (`.github/iast.sh`) while every operation of the API description is called once, and reports input that reaches SQL, a file or a command. No account and no secret: the findings go to a receiver in the same Docker network. Every finding fails unless `.github/iast-accepted.tsv` accepts it with a reason; so does an operation that the script does not call. Each run tests itself: the routes of `src/iast` are vulnerable on purpose (only in the jar of the scan) and the agent must report them. Locally: `./gradlew bootJar iastFiles test`, then `.github/iast.sh` (needs Docker) |
| `policy` | yes | OPA policies (`policy/*.rego`, run by Conftest in `.github/policy.sh`) over the workflows (permissions stated, no `pull_request_target`, actions pinned to a commit, a secret only in a job with an environment), the Dockerfile (base image by digest, not root) and `fly.toml` (HTTPS only, health check). The policies have tests of their own (`policy/*_test.rego`). A change of a policy is a change of the harness (`harness-integrity`) |
| `harness-integrity` | yes | `.github/harness-integrity.sh` (script and list of files from `main`) compares the files of the gates (CI, hooks, policies, check configuration, Vale rules, glossaries, thresholds, baselines) with `main`. Every change needs `Harness-Change: <reason>` in a commit message, and so does every suppression that is added in the code (`@SuppressWarnings`, `eslint-disable`, ...); the review checks the reason. The exception lists (`.github/fossa-accepted.tsv`, `.trivyignore`) are guarded like the other files. The script has a test of its own. Skipped for Dependabot |
| `license-scan` | yes | the licences of the Gradle and pnpm dependencies against the policy in FOSSA (`.fossa.yml`). The job `dependency-analysis` uploads the dependencies once for this check and `vulnerability-scan`; `.github/fossa-issues.sh` reads the issues by category and fails when the analysis did not finish. Needs the secret `FOSSA_API_KEY`, also as Dependabot secret. An accepted finding is listed in `.github/fossa-accepted.tsv` with a reason, and `.github/fossa-ignore.sh` ignores it in FOSSA before the check, also for a new version of the package with the same licence; a new licence or package fails until it is listed |
| `vulnerability-scan` | yes | the known vulnerabilities (and the quality issues, if switched on) that FOSSA finds in the same dependencies, transitive ones too. Trivy does not replace it: its database lacked known vulnerabilities of Maven packages that FOSSA reports |
| `commit-messages` | | every commit of a pull request is a Conventional Commit (`.github/release.sh lint`). Skipped for Dependabot |
| `deploy` | | on `main` only, after `build`, `image-scan`, `dast`, `iast` and `policy`: `flyctl deploy` |
| `release` | | on `main` only, after `deploy`: tags the deployed commit with the next Semantic Version and creates the GitHub release (see Versions) |

On pull requests CI also runs `./gradlew eventEvolutionCheck` (not part of `build`, it needs the git history):
an event changes only additively, a break needs a migration of the outbox in the same pull request.

### Locally, before a commit

`.githooks/pre-commit` refuses a commit with a secret (gitleaks), a typo, a Markdown finding, a
diagram that does not render, a configuration that breaks a policy (`policy/`), or Java or TypeScript that does not compile under the type checks.
The stop hook of Claude Code (`.claude/hooks/fast-checks-stop.sh`) runs the same checks, without gitleaks. What either
of them has passed, neither runs again on the same content (`.githooks/passed-checks.sh`).
`.githooks/pre-push` refuses a push while `origin` has commits of the branch that you do not have;
the old versions of your own commits after a rebase or an amend do not count (push them with
`--force-with-lease`), and `ALLOW_REWRITE=1` lets a deliberate drop pass.

### Versions

The project follows [Semantic Versioning](https://semver.org). The version is the latest tag `vMAJOR.MINOR.PATCH`;
nothing is edited by hand. `.github/release.sh next` reads the Conventional Commits since that tag: `feat` raises
the minor version, `fix` and `perf` the patch version, `!` after the type (`feat!: ...`) or `BREAKING CHANGE:` in the
body the major version. `docs`, `test`, `build`, `ci`, `chore`, `refactor` and `style` alone make no release.
The first release is `v0.1.0`. After a successful deploy of `main`, the `release` job creates the tag and the GitHub
release with generated notes. `version` in `build.gradle` stays a development placeholder.

### Nightly

| Workflow | What it does |
|----------|--------------|
| `vulnerabilities-nightly.yml` | scans the pinned base image (Trivy) and the dependencies of `main` (FOSSA) and keeps one issue "Known vulnerabilities" while there are findings |
| `links-nightly.yml` | checks every URL of the Markdown files and the live app (logged in) and keeps one issue "Broken links" while there are findings or the check itself fails |

### Dependencies

Dependabot (`.github/dependabot.yml`) opens pull requests for outdated and vulnerable dependencies
of Gradle, pnpm, the base image and the GitHub Actions. `dependency-updates.yml` merges one when
the required checks are green and starts the deploy; a red one gets a comment and is not merged.
`dependabot-rebase.yml` asks Dependabot to rebase a red pull request that is behind `main` and was based on a
commit of `main` without green CI, once the CI of `main` has passed, so that a fix of `main` reaches the pull
requests without a human; when Dependabot does not react, it asks again after a day. It also merges a green update that `dependency-updates.yml` left behind because its CI took
too long, one per run, and asks for a rebase when a required check is newer than the pull request. It runs every night as well, and after the CI of an update that a workflow merged (job `sweep` of `ci.yml`).
An issue of an update is closed when the pull request of Dependabot is merged or closed. A pull request that is red on a green base fails because
of its own update: the workflow opens an issue for it, one per pull request, as the GitHub App
`fourteen-harness-author`.

That issue starts `dependency-fix.yml`. Claude Code takes over the update in the devcontainer, with the skill
`dependency-fix` and a read-only token; its commits leave the job as a Git bundle. A second job without an LLM
checks the form of the bundle, pushes it to `agent/dependency-<issue>` and opens a pull request, which a
human reviews and merges. Because a pull request runs its own workflows before anybody has read them, that job
pushes a changed workflow only when it gets no more rights: a version of an action from the pull request of
Dependabot, or other inputs of an action (`policy/agent_workflow.rego`). Any other change of a workflow goes to a human. When its CI is red, the agent runs once more. After that, or when a run gives nothing,
the issue gets a comment and the label `needs-human`. For an open issue a human can start the agent again
by hand: `gh workflow run dependency-fix.yml -f issue=<number>`. For a new major version of PostgreSQL
`dependabot-rebase.yml` does that itself, once: while Fly has no image of it, the issue has the label
`waits-for-fly-image`, and the first night with the image starts the agent. The deterministic part is `.github/dependency-fix.sh`.

### Review of the decisions

`adr-review.yml` checks every pull request against the [decisions](docs/adr/README.md) after a green CI. A script
selects the ADRs that apply; without one the check `adr-review` is green at once. Otherwise Claude Code judges the
change, one call per ADR, with nothing but read access to a copy of the files. A job without an LLM
(`.github/adr-check.sh`) closes the check as the GitHub App `fourteen-harness-reviewer` and comments on a finding.
A review that fails does not block: the check says "not checked". The check is required, and counts only
from that App (`infra/github.sh`).

## Infrastructure

Production is built and kept by `.github/workflows/infra.yml` (`infra/reconcile.sh`): on a push
that changes `infra/` or `fly.toml`, every night, and on request. It only runs code of `main`. In
this order:

| Script | What it ensures |
|--------|-----------------|
| `infra/reconcile.sh` | the Fly app `harness-fourteen-it` with a public IPv6 and a shared IPv4 address, the unmanaged Postgres `harness-fourteen-it-db` (one machine, 1 GB volume, the memory of the service `db` in `compose.yaml`, snapshots kept 30 days), `DATABASE_URL`, the login of the app, the DNS record and the certificate of <https://harness.fourteen-it.de>, exactly one app machine |
| `infra/dns.sh` | `harness` is a `CNAME` to `harness-fourteen-it.fly.dev` at IONOS; every other record is left alone |
| `infra/github.sh` | the required checks of `main`, the merge method of pull requests (only rebase), auto-merge (allowed), the Dependabot security updates, and the environments `agent`, `review` and `production` (only for `main`; they hold the secrets). A new required check is added here, in the commit that adds it |
| `infra/github-app.sh` | reports only, in a job per App with the environment of its key: each GitHub App of the agents has the permissions and events of its manifest ([`.github/apps/`](.github/apps/README.md)), is private, is installed once in the organization for selected repositories with the same permissions, and its token sees this repository only. The permissions of an App can only be changed in the settings of the organization |
| `infra/agent-token.sh` | reports only, in the job of the author App: the OAuth token of Claude Code expires within 30 days, or its date is missing |
| `infra/restore-check.sh` | Monday night and on request (`migrate-copy.yml`, called by `infra.yml`): restores the latest snapshot into a scratch Postgres, counts the notes, dumps the copy and removes it; `infra/migrate-check.sh` then runs the Flyway migrations of `main` on the dump in a local Postgres, in a step without a token of Fly. Fails if the restore does not work, there are no notes, a migration fails or removes rows, or the schema of the copy differs from `src/test/resources/schema/schema.txt`. Before `deploy`, `ci.yml` runs the same (without the note count) when the migrations differ from those of the last successful deploy |

Every change a run makes, and a failed run, is written to the issue "Infrastructure drift"; a run
that finds nothing to do closes it.

Tests: `infra/test/run.sh` (in `build`) runs the scripts against fake `flyctl`, `gh` and `curl`.
`infra-test.yml` (weekly and on request) builds a copy of production next to it with
`infra/test/integration.sh`, breaks it, checks the repair, restores a snapshot, creates, breaks
and repairs a DNS record of the copy, deploys the jar to the copy and calls its API, and removes
it all.

A workflow of a pull request runs before anybody has read it. So a secret lives in the environment `production`,
`agent` or `review`, which only jobs of `main` may use, and not in the repository (`gh secret set <name> --env production`).
Only `FOSSA_API_KEY` is a secret of the repository, because the scan runs on pull requests.

A human provides these once, as GitHub secrets (and the variables `FLY_ORG` and `CLAUDE_CODE_OAUTH_TOKEN_EXPIRES`), and nothing else:

| Name | What |
| --- | --- |
| `FLY_ORG_TOKEN` | in the environment `production`: Fly org token (`fly tokens create org`), for `infra.yml` and `infra-test.yml` |
| `FLY_API_TOKEN` | in the environment `production`: Fly deploy token of the app, for `ci.yml` (`fly tokens create deploy --app harness-fourteen-it`, after the first run of `infra.yml`) |
| `APP_LOGIN_NAME`, `APP_LOGIN_PASSWORD` | in the environment `production`: the one login of the app |
| `IONOS_API_KEY` | in the environment `production`: key of the IONOS hosting DNS API (`<prefix>.<secret>`) |
| `INFRA_GITHUB_TOKEN` | in the environment `production`: GitHub token with administration rights on this repository, for `infra/github.sh` |
| `AUTHOR_APP_ID`, `AUTHOR_APP_KEY` | in the environment `agent`: id and private key of the GitHub App `fourteen-harness-author` (`.github/apps/author.json`), which opens the issues and pull requests of the agents |
| `REVIEWER_APP_ID`, `REVIEWER_APP_KEY` | in the environment `review`: id and private key of the GitHub App `fourteen-harness-reviewer` (`.github/apps/reviewer.json`), which publishes the results of the review agents. How to create it: [`.github/apps/README.md`](.github/apps/README.md) |
| `DEPENDABOT_REBASE_TOKEN` | in the environment `agent`: fine-grained token of a user who may push, for the comment that Dependabot obeys (`dependabot-rebase.yml`) |
| `CLAUDE_CODE_OAUTH_TOKEN` or `ANTHROPIC_API_KEY` | in the environment `agent`: pays for the agent. The OAuth token (`claude setup-token`) uses the subscription and goes first; the workflow never changes to the key on its own when the token fails |
| `CLAUDE_CODE_OAUTH_TOKEN_EXPIRES` | a repository variable, no secret: the day the OAuth token expires (`YYYY-MM-DD`), to be set with every new token |

A rotated secret takes effect with the next run of `infra.yml` and the next deploy.

## Keeping secrets out of the repository

- GitHub secret scanning with push protection blocks a push that contains a known token.
- `.gitleaks.toml` adds the tokens of this project; the pre-commit hook and `secret-scan` use it.
- The app masks the values of environment variables whose name contains PASSWORD, TOKEN, SECRET,
   KEY or `DATABASE_URL` in its logs.

**A secret that was pushed is compromised.** The repository is public and the history is copied
within seconds, so removing the commit does not help. Revoke and replace it at once (Fly token:
`fly tokens revoke`, GitHub token: its settings page, login or database password: set a new one),
update the secret where it is used, and only then clean up the history.

## License

The source is public, but not free for commercial use: [PolyForm Noncommercial License 1.0.0](LICENSE). You may
use, change and share it for any noncommercial purpose; commercial use needs a separate license from FOURTEEN IT UG (haftungsbeschränkt).
