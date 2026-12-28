#!/bin/sh

set -eu

repository_root=$(CDPATH='' cd -- "$(dirname "$0")/.." && pwd)
project="upgrade-postgres-test-$$"
output=$(mktemp)

compose() {
  docker compose --project-directory "${repository_root}" --project-name "${project}" --profile upgrade "$@"
}

clean_up() {
  compose down --volumes --remove-orphans > /dev/null 2>&1 || true
  rm -f "${output}"
}
trap clean_up EXIT HUP INT TERM

compose up --detach --wait db-16
compose exec -T db-16 psql --username sonar --dbname sonar --quiet \
  --command "CREATE TABLE projects (name text); INSERT INTO projects VALUES ('kept-through-upgrade');"
compose stop db-16

if compose up --detach --wait db > /dev/null 2>&1; then
  exit 1
fi
compose logs db > "${output}" 2>&1
grep -Fq 'docker compose --profile upgrade run --rm db-upgrade' "${output}"
compose rm --force --stop db

if ! compose run --rm db-upgrade > "${output}" 2>&1; then
  cat "${output}" >&2
  exit 1
fi
grep -Fq 'PostgreSQL 16 data is copied into PostgreSQL 19' "${output}"
compose down

compose up --detach --wait db
test "$(compose exec -T db psql --username sonar --dbname sonar --tuples-only --no-align \
  --command "SELECT name FROM projects")" = "kept-through-upgrade"
test "$(compose exec -T db psql --username sonar --dbname sonar --tuples-only --no-align \
  --command "SHOW server_version_num" | cut -c1-2)" = "19"
over_network="PGPASSWORD=\"\${POSTGRES_PASSWORD}\${1}\" psql --host db --username \"\${POSTGRES_USER}\" --dbname sonar --command 'SELECT 1'"
compose run --rm --no-deps --entrypoint bash db-upgrade -c "${over_network}" over-network > /dev/null
if compose run --rm --no-deps --entrypoint bash db-upgrade -c "${over_network}" over-network -wrong > /dev/null 2>&1; then
  exit 1
fi

if compose run --rm db-upgrade > "${output}" 2>&1; then
  exit 1
fi
grep -Fq 'nothing was copied' "${output}"
