# Policy for the Fly configuration (fly.toml).
package fly

import rego.v1

deny contains msg if {
	input.http_service.force_https != true
	msg := "http_service.force_https must be true"
}

deny contains msg if {
	count(object.get(input.http_service, "checks", [])) == 0
	msg := "http_service has no health check"
}
