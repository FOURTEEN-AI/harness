---
name: coverage-wheel
description: Edit the Harness Coverage Wheel (docs/Harness Coverage Wheel.html) - tick or untick a check, change what an entry says about this project, add, remove or mark an entry n/a. Use whenever the user asks to update the wheel, "tick" a check, or when a change makes a wheel entry out of date.
---

# Editing the Harness Coverage Wheel

The source is `docs/Harness Coverage Wheel.html`. It is one static file: the HTML inventory is the
data and a script at the bottom draws the wheel from it. Read the script (search for
`The inventory in the HTML is the data`) before you change anything; it is short and it settles
what each attribute means.

## What each attribute means

One entry is one `<li>` inside a `section.grp` (a group such as Testing or Security):

```html
<li data-class="R" data-id="unit-tests" data-closed="Partial"><input type="checkbox" checked disabled aria-label="Unit tests">...
```

| Part | Meaning | Changes when |
| --- | --- | --- |
| `checked` on the `<input>` | **The project has this check.** This is the state of the project and the only thing the percentage counts. | the project gains or loses the check |
| `data-closed` | **How well an agent can close the loop on its own, in general:** `Yes` = a tool does it, `Partial` = tool and human, `No` = human only. A property of the kind of check, not of this project. | almost never |
| `data-class` and the chip letter | The class: `G` = extrinsic (chip `E`, "turn it on"), `A` = hybrid (chip `H`), `R` = intrinsic (chip `I`, "you define it"). | almost never |
| `data-na` | Not applicable to this project: the entry stays in the list but is neither covered nor a gap. | the user decides it does not apply |
| `data-id` | Stable id, kebab-case, unique. | never (not on rename either) |

The reference for `data-closed` and `data-class` is the original wheel of Semantic Anchors
(<https://llm-coding.github.io/Semantic-Anchors/harness-coverage-wheel.html>), where each entry says
`Closed-loop: Yes|Partial|No` in its text. Compare with it when in doubt; our values must match it.

Do not mix these up. `data-closed="Yes"` does not mean "done" and `Partial` does not mean "half
done in this project". Ticking a check is `checked`, nothing else. Reading the attribute names is
not enough; this was gotten wrong before.

## The text of an entry

The `.body` has up to three paragraphs, in this order, in English:

- `<p class="impl"><b>In this project:</b> ...` what exists, with the real names (test classes,
  Gradle tasks, files) in `<code>`, and what is missing. Only for entries the project has at least
  partly.
- `<p class="when"><b>When it runs:</b> ...` where it runs: the stop hook, the pre-commit hook, the
  `build` job of CI (`./gradlew build`). Say which of them, and which not.
- `<p><b>What it checks:</b> ...` the generic description. Leave it alone.

Ground every statement in the repository: open the build file, the hooks (`.githooks/`,
`.claude/settings.json`) and the workflows (`.github/workflows/`) and check that the thing exists
and runs where you say. Do not write what a check would do in theory.

## Ticking a check

Tick only when the check does what its name promises in this project and runs automatically
(hook or CI). A part that exists but leaves the point open stays unticked, and the gap is written
in "In this project", for example "Only the static part ...", "Backend only ...". When it is
borderline, ask the user instead of deciding.

To tick: add `checked` to the `<input>` and update `impl` and `when` to the new state. Do not
change `data-closed`. To untick, do the reverse and describe what is missing.

## Adding, removing or marking an entry

- Add the `<li>` to the right group, with a new `data-id`, the class and chip, `data-closed`, the
  `<span class="prop">` (two or three words) and the body. Copy a neighbour of the same class.
- Each group header states its size (`<span class="cnt">13 layers</span>`). It is static text:
  update it when you add or remove an entry (count the `<li>` of that group, n/a ones included).
- n/a: add `data-na` to the `<li>` and put the reason in a `<p class="why-na">`; look at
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

- Commit the source on `main` only. `gh-pages` holds a generated copy of it (`pages.yml` copies
  the file when a push to `main` changes it); never edit `gh-pages` by hand.
- A push to `main` also starts the deploy to Fly. Push only when the user asks.
- Keep the change to what was asked: one tick is one entry, not a rewrite of the neighbours.
