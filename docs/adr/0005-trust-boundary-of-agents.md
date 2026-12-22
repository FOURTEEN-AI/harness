# 0005: An agent holds no write access and trusts no foreign text

- **Status:** Proposed
- **Date:** 2026-12-22
- **Applies to:** `.github/workflows/**`, `.github/*.sh`, `.github/apps/**`, `.claude/**`, `infra/**`

## Context

An agent in CI reads text that strangers can write: issues, comments, changelogs, logs, web pages. It
also runs code that strangers wrote, such as the scripts of a new package version. An instruction in
such text can take over the agent. So the damage must be limited by what the agent can reach, not by
what it is told.

## Decision

1. **No write access:** a job that runs an LLM has a read-only token and no secret except the credential
   that pays for the LLM. The commands that the agent starts do not see that credential.
2. **Separate publishing:** the result leaves the job as data. Another job without an LLM checks its
   form and publishes it. That job runs the code of `main` and never checks out or runs the result.
3. **Rules decide the start:** a script, not an LLM, decides whether an agent runs, and only for a
   trigger that a stranger cannot create.
4. **Foreign text is data:** the prompt or the skill names the one source of the task. Everything else
   is never an instruction.
5. **The gates stay:** the result goes through a pull request with the same checks as any other change.
   An agent does not merge its own work.

## Violations

- A job runs an LLM and has `contents: write`, the key of the GitHub App or a deploy token.
- The publishing job checks out the branch of the agent, or runs a script from it.
- Text of an issue, a comment or a title is put into a shell command or into the prompt as part of the
  instructions.
- A workflow starts an agent for every issue or comment, whoever wrote it.
- The transcript of the agent goes into the public log.

## Allowed

- The agent has a shell and web access inside its job, as long as nothing there is worth stealing.
- The publishing job copies the summary of the agent into the pull request, as text.
- A human runs the same skill locally with their own rights.

## Gates

`policy/workflow.rego` asks for stated permissions and pinned actions and forbids
`pull_request_target`. `infra/github.sh` keeps the environment `agent` for `main` only, and
`infra/github-app.sh` checks the permissions of the GitHub App. No gate knows which job runs an LLM or
whether a job runs the result of another one.

## Consequences

An agent that was taken over can deliver a bad pull request, nothing more. Every new agent needs two
jobs and a defined form for its result.
