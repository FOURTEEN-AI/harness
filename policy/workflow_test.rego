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
