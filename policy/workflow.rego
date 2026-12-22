# Policy for the GitHub Actions workflows (.github/workflows/*.yml).
package workflow

import rego.v1

# Every job states its token permissions, or the workflow does for all jobs.
deny contains msg if {
	not input.permissions
	some name, job in input.jobs
	not job.permissions
	msg := sprintf("job %q has no permissions: and the workflow has none either", [name])
}

# pull_request_target runs code of a pull request with the secrets of the base repository.
deny contains msg if {
	"pull_request_target" in object.keys(object.get(input, "on", {}))
	msg := "pull_request_target is not allowed"
}

deny contains msg if {
	input.on == "pull_request_target"
	msg := "pull_request_target is not allowed"
}

# Actions are pinned to a commit, not to a tag that can move. Local actions and the actions of the
# same repository (./...) need no pin.
deny contains msg if {
	some name, job in input.jobs
	some step in job.steps
	uses := step.uses
	not startswith(uses, "./")
	not regex.match(`@[0-9a-f]{40}$`, uses)
	msg := sprintf("job %q: %q is not pinned to a commit SHA", [name, uses])
}

# A pull request runs the workflows of its own branch, before anybody has read them. A secret that such
# a job must not get lives in an environment that only main may use (infra/github.sh), so a job that
# reads one names its environment. FOSSA_API_KEY is for the scan of pull requests. A job that calls a
# workflow cannot name one: it passes `secrets: inherit`, and the called job names it.
open_secrets := {"FOSSA_API_KEY", "GITHUB_TOKEN"}

secrets_in(value) := {name |
	walk(value, [_, text])
	is_string(text)
	some match in regex.find_all_string_submatch_n(`secrets\.([A-Za-z0-9_]+)`, text, -1)
	name := match[1]
}

deny contains msg if {
	some name, job in input.jobs
	not job.environment
	some secret in secrets_in(job) - open_secrets
	msg := sprintf("job %q reads the secret %s without an environment", [name, secret])
}

deny contains msg if {
	some secret in secrets_in(object.get(input, "env", {})) - open_secrets
	msg := sprintf("the workflow gives the secret %s to every job: name it in the job that needs it", [secret])
}

# Every secret at once, or one by a computed name: nobody can see which.
deny contains msg if {
	some name, job in input.jobs
	walk(job, [_, text])
	is_string(text)
	regex.match(`\$\{\{[^}]*\bsecrets\b[^.A-Za-z0-9_]`, text)
	msg := sprintf("job %q reads the secrets without naming one", [name])
}
