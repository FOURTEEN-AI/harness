# What the Dependabot agent may change in a workflow without a human (.github/dependency-fix.sh check):
# the version of an action that a step uses already, to one that the pull request of Dependabot has, and
# the inputs of that action, without a new expression. Everything else is denied: a pull request runs
# its own workflows before anybody has read them, and a workflow can give itself rights.
#
# Input (conftest --combine): the files old/<name>, new/<name> and bot/<name>, the last ones from the
# pull request of Dependabot.
package agent_workflow

import rego.v1

files(kind) := {name: file.contents |
	some file in input
	startswith(file.path, concat("", [kind, "/"]))
	name := trim_prefix(file.path, concat("", [kind, "/"]))
}

old := files("old")

new := files("new")

# "owner/repository@commit" as Dependabot wrote it.
bot_uses contains uses if {
	some file in files("bot")
	some job in file.jobs
	some step in job.steps
	uses := step.uses
}

action(uses) := split(uses, "@")[0]

# A workflow without the parts that may change.
frame(file) := object.union(
	object.remove(file, ["jobs"]),
	{"jobs": {name: job_frame(job) | some name, job in file.jobs}},
)

job_frame(job) := object.union(
	object.remove(job, ["steps"]),
	{"steps": [object.remove(step, ["uses", "with"]) | some step in object.get(job, "steps", [])]},
)

expressions(step) := {expression |
	walk(object.get(step, "with", {}), [_, value])
	is_string(value)
	some i, part in split(value, "${{")
	i > 0
	expression := trim_space(split(part, "}}")[0])
}

same_frame(name) if frame(old[name]) == frame(new[name])

deny contains msg if {
	some name in object.keys(old) | object.keys(new)
	not same_frame(name)
	msg := sprintf("%s: more changes than versions and inputs of actions", [name])
}

version_allowed(before, after) if before == after

version_allowed(before, after) if {
	action(before) == action(after)
	after in bot_uses
}

deny contains msg if {
	some name, file in new
	some job, i
	step := file.jobs[job].steps[i]
	before := object.get(old[name].jobs[job].steps[i], "uses", "")
	not version_allowed(before, object.get(step, "uses", ""))
	msg := sprintf("%s: job %s, step %d: uses an action or a version that is not from Dependabot", [name, job, i + 1])
}

deny contains msg if {
	some name, file in new
	some job, i
	step := file.jobs[job].steps[i]
	count(expressions(step) - expressions(old[name].jobs[job].steps[i])) > 0
	msg := sprintf("%s: job %s, step %d: an input has a new expression", [name, job, i + 1])
}
