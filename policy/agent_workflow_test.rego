package agent_workflow_test

import rego.v1

import data.agent_workflow

v1 := "actions/setup-java@1111111111111111111111111111111111111111"

v2 := "actions/setup-java@2222222222222222222222222222222222222222"

base_step := {"uses": v1, "with": {"java-version": 25, "token": "${{ github.token }}"}}

workflow(step) := {
	"true": {"pull_request": null},
	"permissions": {"contents": "read"},
	"jobs": {"a": {"runs-on": "ubuntu-latest", "steps": [{"run": "true"}, step]}},
}

denied(after, bot) := result if {
	result := agent_workflow.deny with input as [
		{"path": "old/ci.yml", "contents": workflow(base_step)},
		{"path": "new/ci.yml", "contents": after},
		{"path": "bot/ci.yml", "contents": workflow({"uses": bot})},
	]
}

test_the_version_of_dependabot_passes if count(denied(workflow(object.union(base_step, {"uses": v2})), v2)) == 0

test_another_version_is_denied if count(denied(workflow(object.union(base_step, {"uses": v2})), v1)) == 1

test_another_action_is_denied if {
	other := "evil/setup-java@2222222222222222222222222222222222222222"
	count(denied(workflow(object.union(base_step, {"uses": other})), other)) == 1
}

test_changed_and_renamed_inputs_pass if {
	count(denied(workflow({"uses": v1, "with": {"java-version": 26, "github-token": "${{ github.token }}"}}), v1)) == 0
}

test_a_new_expression_is_denied if {
	count(denied(workflow({"uses": v1, "with": {"java-version": "${{ secrets.X }}"}}), v1)) == 1
}

test_a_second_expression_in_one_input_is_denied if {
	count(denied(workflow({"uses": v1, "with": {"token": "${{ github.token }}${{ secrets.X }}"}}), v1)) == 1
}

test_an_expression_in_a_nested_input_is_denied if {
	count(denied(workflow({"uses": v1, "with": {"x": ["${{ secrets.X }}"]}}), v1)) == 1
}

test_a_run_step_that_becomes_an_action_is_denied if {
	after := json.patch(workflow(base_step), [{"op": "add", "path": "/jobs/a/steps/0/uses", "value": v1}])
	count(denied(after, v1)) == 1
}

test_everything_else_is_denied if {
	every patch in [
		{"op": "replace", "path": "/permissions/contents", "value": "write"},
		{"op": "replace", "path": "/true", "value": "push"},
		{"op": "add", "path": "/env", "value": {"A": "b"}},
		{"op": "add", "path": "/jobs/a/permissions", "value": {"contents": "write"}},
		{"op": "add", "path": "/jobs/a/environment", "value": "production"},
		{"op": "add", "path": "/jobs/a/if", "value": "always()"},
		{"op": "add", "path": "/jobs/b", "value": {"steps": []}},
		{"op": "add", "path": "/jobs/b", "value": {"uses": "./.github/workflows/x.yml"}},
		{"op": "replace", "path": "/jobs/a/steps/0/run", "value": "false"},
		{"op": "add", "path": "/jobs/a/steps/1/if", "value": "always()"},
		{"op": "add", "path": "/jobs/a/steps/1/env", "value": {"A": "b"}},
		{"op": "add", "path": "/jobs/a/steps/-", "value": {"run": "true"}},
		{"op": "remove", "path": "/jobs/a/steps/0"},
		{"op": "remove", "path": "/jobs"},
	] {
		count(denied(json.patch(workflow(base_step), [patch]), v1)) > 0
	}
}

test_a_new_and_a_deleted_file_are_denied if {
	file := workflow(base_step)
	count(agent_workflow.deny) > 0 with input as [{"path": "new/x.yml", "contents": file}]
	count(agent_workflow.deny) > 0 with input as [{"path": "old/x.yml", "contents": file}]
}
