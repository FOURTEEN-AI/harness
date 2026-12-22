---
name: harness-wheel
description: Edit the Harness Wheel (docs/Harness Wheel.html) - tick or untick an entry, change what an entry says about this project, add, remove or mark an entry n/a, or change its side, scope, executor, origin or review mark. Use whenever the user asks to update the wheel, "tick" a check, or when a change makes a wheel entry out of date.
---

# Editing the Harness Wheel

The source is `docs/Harness Wheel.html`. It is one static file: the HTML inventory is the data and
a script at the bottom draws the wheel from it. Read the script (search for
`The inventory in the HTML is the data`) before you change anything; it is short and it settles
what each attribute means.

The wheel has two halves. The left half is the **generating** side: what produces good work in the
development workflow (context and instructions, specification such as tests and types, workflow,
tooling such as autofixers). The right half is the **verifying** side: what judges a result. An
entry belongs to exactly one side, by what it is, not by where it runs: a test the agent writes
with the code is specification (left); the check that approved tests stay unchanged is
verification (right). A tool that both fixes and checks is two entries (Formatter autofix left,
Formatter right).

The harness runs on its own: no entry waits for a human. Humans are informed and steer afterwards;
the review mark says where.

## What each attribute means

One entry is one `<li>` inside a `section.grp`; the section carries `data-side` (`gen` or `ver`):

```html
<li data-id="code-review" data-exec="llm" data-origin="own" data-scope="harness" data-review><input type="checkbox" disabled aria-label="Code review">...
```

| Part | Meaning | Target or state | Changes when |
| --- | --- | --- | --- |
| `checked` on the `<input>` | **The project has this entry.** The only thing the percentage counts. | state | the project gains or loses it |
| `data-exec` | **Who runs it:** `det` = deterministic (script, hook, tool, generator), `llm` = an LLM (agent follows an instruction or judges). At most an LLM decides, never a human. One value: the one that makes the judgement; split the entry when that is not enough. | target | almost never |
| `data-origin` | **How it is built here:** `tool` = a tool carries it, even with our rules or configuration (gitleaks, ArchUnit rules, Semgrep rules, Vale styles); `own` = our own code carries it (scripts, a test whose logic is ours with JUnit only as runner). An LLM is infrastructure, not a tool: an agent, prompt or skill of ours is `own`; a finished LLM product would be `tool`. For an entry the project lacks: the planned build. | state | the build changes |
| `data-scope` | **Where its basis lives, for this harness:** `harness` = the same in every project with this harness (architecture and ADRs included: a project takes them over), `param` = the same with values that are chosen for the project (budgets, SLOs, ports); a value that follows from a rule of the harness (packages from the test strategy) or is measured from the history of the project (a baseline) does not make an entry `param`, `project` = rests on content of the project (tests, glossary, EventStorming model, quality scenarios). | target | almost never |
| `data-review` | **Prepared for asynchronous human review:** set where a human can sensibly re-examine the result, because it contains discretion or has consequences someone could judge differently (reviews, threat model, accepted exceptions, automatic merges). Purely binary checks (compiler) have none. | target | almost never |
| `data-na` | Not applicable to this project: the entry stays in the list but is neither covered nor a gap. | state | the user decides it does not apply |
| `data-id` | Stable id, kebab-case, unique. | | never (not on rename either) |

Do not mix target and state. `data-exec`, `data-scope` and `data-review` say where an entry belongs
in the autonomous harness; whether it exists here is only `checked`. `data-origin` is the one
attribute that follows the build of this project.

In the wheel: shape and colour = scope (circle blue = harness, square magenta = parameterized,
triangle orange = project), filled = covered, then outwards the eye emoji (review). The list and the
popup show every mark: the robot emoji for an LLM or the gear emoji for deterministic, the
round 14 logo for own development or the toolbox emoji for a tool, and the eye. The chip and the marks of the list are drawn from the same
attributes; do not write them into the HTML.

## The name of an entry

The name says what the entry checks or produces, not which tool does it: "Architecture rules",
not "ArchUnit". The tools that are actually used and carry the entry follow in parentheses:
"Architecture rules (ArchUnit)". No parentheses for our own development, for an entry the
project lacks, and never tools that are only examples. When the tool changes, the parentheses
change; the `aria-label` of the `<input>` repeats the name. Texts that point to another entry use
its name.

## The text of an entry

The `.body` has up to three paragraphs, in this order, in English:

- `<p class="impl"><b>In this harness:</b> ...` what exists, with the real names of the harness
  (scripts, Gradle tasks, workflows, architecture tests) in `<code>`, and what is missing. Only for
  entries the project has at least partly. Describe the mechanism of the harness, not the
  application built on it: no domain classes, use cases or data of a context (write "an API test
  per context", "the value types", not the class names of the notes domain).
- `<p class="when"><b>When it runs:</b> ...` where it runs: the stop hook, the pre-commit hook, the
  `build` job of CI (`./gradlew build`). Say which of them, and which not.
- `<p><b>What it checks:</b> ...` the generic description (`What it does:` on the generating side).
  Leave it alone.

Ground every statement in the repository: open the build file, the hooks (`.githooks/`,
`.claude/settings.json`) and the workflows (`.github/workflows/`) and check that the thing exists
and runs where you say. Do not write what a check would do in theory.

## Ticking a check

Tick only when the check does what its name promises in this project and runs automatically
(hook or CI). A part that exists but leaves the point open stays unticked, and the gap is written
in "In this harness", for example "Only the static part ...", "Backend only ...". When it is
borderline, ask the user instead of deciding.

To tick: add `checked` to the `<input>` and update `impl` and `when` to the new state, and
`data-origin` if the build is not the planned one. Do not change `data-exec`, `data-scope` or
`data-review` for a tick. To untick, do the reverse and describe what is missing.

## Adding, removing or marking an entry

- Add the `<li>` to the right group of the right side, with a new `data-id`, `data-exec`,
  `data-origin`, `data-scope`, `data-review` if it applies, an empty `<span class="chip" aria-hidden="true"></span>`
  before the name, the `<span class="prop">` (two or three words) and the body. Copy a neighbour.
- Each group header states its size (`<span class="cnt">13 entries</span>`). It is static text:
  update it when you add or remove an entry or mark one n/a (count the `<li>` of that group without
  the n/a ones).
- n/a: add `data-na` to the `<li>` and leave it in its group (the script shows it in the section
  "Not applicable" at the end of the list, with its side and group), and put the reason in a `<p class="why-na">`; look at
  `symbolic-execution` for the shape.
  Every n/a entry also needs its premises in `.github/na-premises.sh` (a function named like the
  `data-id`, and a case in `.github/na-premises.test.sh`); the script fails for an n/a entry without one.
  Name the check in the `why-na` text.

## After the edit

- Check the result in the file: for a tick, `grep -o '<li[^>]*data-id="<id>"[^>]*><input[^>]*>'`
  must show `checked`; the percentage is computed by the script, there is nothing to keep in sync.
- The page must still work: open it (Live Server is in the devcontainer) or at least check that the
  HTML is well-formed and the group counts still match.
- Run the spell and typo checks the pre-commit hook runs on the staged file (`typos`).

## Publishing

- The source can change on a branch, with the change that it describes. `gh-pages` holds a generated copy of it (`pages.yml` copies
  the file when a push to `main` changes it); never edit `gh-pages` by hand.
- A push to `main` also starts the deploy to Fly. Push only when the user asks.
- Keep the change to what was asked: one tick is one entry, not a rewrite of the neighbours.
