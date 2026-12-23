# The one place of the PostgreSQL image of the harness: the tests, the local loop (compose.yaml)
# and the checks of infra/ read it (PostgresImage, `postgres_image` of infra/lib.sh). Dependabot
# proposes a new version here. The pull request stays red (PostgresVersionTest) until `production`
# names the same major version; after the merge infra/reconcile.sh upgrades production to it.
FROM postgres:19-alpine
