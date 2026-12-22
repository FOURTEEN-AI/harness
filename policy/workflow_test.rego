package workflow_test

import rego.v1

import data.workflow

pinned := "actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1"

test_good_workflow_passes if {
	count(workflow.deny) == 0 with input as {
		"on": {"push": {}},
		"jobs": {"a": {"permissions": {"contents": "read"}, "steps": [{"uses": pinned}, {"run": "true"}]}},
	}
}

test_workflow_level_permissions_pass if {
	count(workflow.deny) == 0 with input as {
		"permissions": {},
		"on": {"push": {}},
		"jobs": {"a": {"steps": [{"run": "true"}]}},
	}
}

test_job_without_permissions_is_denied if {
	count(workflow.deny) == 1 with input as {"on": {"push": {}}, "jobs": {"a": {"steps": [{"run": "true"}]}}}
}

test_pull_request_target_is_denied if {
	"pull_request_target is not allowed" in workflow.deny with input as {
		"on": {"pull_request_target": {}},
		"permissions": {},
		"jobs": {},
	}
}

test_unpinned_action_is_denied if {
	count(workflow.deny) == 1 with input as {
		"on": {"push": {}},
		"permissions": {},
		"jobs": {"a": {"steps": [{"uses": "actions/checkout@v4"}]}},
	}
}

test_local_action_needs_no_pin if {
	count(workflow.deny) == 0 with input as {
		"on": {"push": {}},
		"permissions": {},
		"jobs": {"a": {"steps": [{"uses": "./.github/actions/x"}]}},
	}
}

job_with(extra) := {"on": {"pull_request": {}}, "permissions": {}, "jobs": {"a": object.union({"steps": [{"run": "true"}]}, extra)}}

test_secret_without_environment_is_denied if {
	workflow.deny == {`job "a" reads the secret FLY_API_TOKEN without an environment`} with input as job_with({"env": {"T": "${{ secrets.FLY_API_TOKEN }}"}})
}

test_secret_in_an_expression_is_found if {
	count(workflow.deny) == 1 with input as job_with({"steps": [{"env": {"T": "${{ inputs.x && secrets.FLY_API_TOKEN || '' }}"}}]})
}

test_secret_with_environment_passes if {
	count(workflow.deny) == 0 with input as job_with({"environment": "production", "env": {"T": "${{ secrets.FLY_API_TOKEN }}"}})
}

test_open_secrets_pass if {
	count(workflow.deny) == 0 with input as job_with({"env": {"T": "${{ secrets.FOSSA_API_KEY }}", "G": "${{ secrets.GITHUB_TOKEN }}"}})
}

test_inherit_passes if {
	count(workflow.deny) == 0 with input as job_with({"uses": "./.github/workflows/x.yml", "secrets": "inherit"})
}

test_secret_for_every_job_is_denied if {
	count(workflow.deny) == 1 with input as object.union(job_with({}), {"env": {"T": "${{ secrets.FLY_API_TOKEN }}"}})
}

test_all_secrets_at_once_are_denied if {
	count(workflow.deny) == 1 with input as job_with({"env": {"T": "${{ toJSON(secrets) }}"}})
	count(workflow.deny) == 1 with input as job_with({"env": {"T": "${{ secrets[matrix.name] }}"}})
}
