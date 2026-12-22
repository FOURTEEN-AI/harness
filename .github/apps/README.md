# GitHub Apps of the agents

One App per role, so that no agent can approve its own work. Each `<role>.json` here is the manifest of
an App: the settings that it must have. Every night `infra/github-app.sh` compares the App on GitHub
with it and reports a difference in the issue "Infrastructure drift". The permissions of an App can only
be changed by a human in the settings of the organization, so nothing repairs them.

| | Author | Reviewer |
|---|---|---|
| Manifest | [author.json](author.json) | [reviewer.json](reviewer.json) |
| Name | `fourteen-harness-author` | `fourteen-harness-reviewer` |
| Task | opens the issues that start an agent, pushes its branch, opens its pull request | sets the checks of the review agents and comments on pull requests |
| May write | issues, contents, pull requests, workflows | checks, pull requests |
| Environment, only for `main` | `agent` | `review` |
| Secrets | `AUTHOR_APP_ID`, `AUTHOR_APP_KEY` | `REVIEWER_APP_ID`, `REVIEWER_APP_KEY` |

The same for both:

- owned by the organization, private, no webhook and no events
- installed once, in the organization, for this repository only
- its key is only for a job without an LLM. That job asks for a token with the permissions that it needs
  (`actions/create-github-app-token`).

## Reviewer

- **For every review agent:** each one gets a check with a name of its own, so each can be required or
  not. An agent that changes code belongs to the author App.
- **Checks count only from this App:** a workflow of a pull request can set a check of any name with its
  `GITHUB_TOKEN`. So before such a check is required, the branch protection must name
  this App as its source.
- **Comments, no approval:** the permission for pull requests would allow an approval, GitHub has no
  smaller one. The job that publishes sends comments only.
- **Credential of Claude:** stays in the environment `agent`. The job that runs the review agent never
  has the key of the App.

`adr-review.yml` uses the App: it sets the check `adr-review` and comments on a finding.

## Creating an App

GitHub lets only a human create and install an App. An owner of the organization does this once:

1. Print the link that fills in the form with the settings of the manifest, open it, compare the
   permissions with the manifest and create the App:

   ```sh
   MANIFEST=.github/apps/reviewer.json GH_REPO=FOURTEEN-AI/harness infra/github-app.sh link
   ```

2. On the page of the App, note the App ID and generate a private key.
3. Under "Install App", install it in the organization, for "Only select repositories": this one.
4. Set the secrets in the environment, which `infra/github.sh` creates with the next run of `infra.yml`:

   ```sh
   gh secret set REVIEWER_APP_ID --env review
   gh secret set REVIEWER_APP_KEY --env review < downloaded-key.pem
   ```

5. Delete the downloaded key file and start the workflow `Infra`. The issue "Infrastructure drift" must
   not name the App.

**Changed permissions:** change the manifest first, then the App, then accept the new permissions in the
installation. **New key:** generate it, set the secret, start `Infra`, then delete the old key on the page
of the App.
