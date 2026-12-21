# The one place of the PostgreSQL image of the harness: the tests, the local loop (compose.yaml)
# and the checks of infra/ read it (PostgresImage, `postgres_image` of infra/lib.sh). Dependabot
# proposes a new version here. The pull request stays red (PostgresVersionTest) until production
# runs that major version and `production` says so.
FROM postgres:19-alpine
