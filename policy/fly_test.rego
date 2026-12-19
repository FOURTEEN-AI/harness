package fly_test

import rego.v1

import data.fly

test_good_config_passes if {
	count(fly.deny) == 0 with input as {"http_service": {"force_https": true, "checks": [{"path": "/"}]}}
}

test_http_is_denied if {
	count(fly.deny) == 1 with input as {"http_service": {"force_https": false, "checks": [{"path": "/"}]}}
}

test_missing_health_check_is_denied if {
	count(fly.deny) == 1 with input as {"http_service": {"force_https": true}}
}
