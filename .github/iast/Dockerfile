# The receiver of the IAST scan (.github/iast.sh): the test agent of Datadog keeps what the Java agent
# sends and gives it back over HTTP. Nothing leaves the machine and no account is needed. A file of
# its own so that Dependabot (ecosystem docker, directory /.github/iast) proposes updates.
FROM ghcr.io/datadog/dd-apm-test-agent/ddapm-test-agent:v1.72.0@sha256:7fa34e6629c382329efc5ae14746067cbe759b8923788f31d6b6fd33c4647a8c
USER 65534
