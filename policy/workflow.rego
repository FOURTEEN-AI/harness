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
