package dockerfile_test

import rego.v1

import data.dockerfile

digest := "eclipse-temurin:25-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a"

good := [
	{"Cmd": "from", "Value": [digest]},
	{"Cmd": "user", "Value": ["10001"]},
]

test_good_dockerfile_passes if {
	count(dockerfile.deny) == 0 with input as good
}

test_unpinned_base_image_is_denied if {
	count(dockerfile.deny) == 1 with input as [
		{"Cmd": "from", "Value": ["eclipse-temurin:25-jre"]},
		{"Cmd": "user", "Value": ["10001"]},
	]
}

test_missing_user_is_denied if {
	count(dockerfile.deny) == 1 with input as [{"Cmd": "from", "Value": [digest]}]
}

test_root_user_is_denied if {
	count(dockerfile.deny) == 1 with input as [
		{"Cmd": "from", "Value": [digest]},
		{"Cmd": "user", "Value": ["root"]},
	]
}
