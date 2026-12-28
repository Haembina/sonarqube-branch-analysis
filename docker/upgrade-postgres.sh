#!/usr/bin/env bash

set -euo pipefail

if [ "$(id -u)" = 0 ]; then
  mkdir -p "${PGDATA}"
  chown postgres:postgres "$(dirname "${PGDATA}")" "${PGDATA}"
  chmod 700 "${PGDATA}"
  exec gosu postgres bash "${BASH_SOURCE[0]}"
fi

if [ -s "${PGDATA}/PG_VERSION" ]; then
  printf '%s\n' "PostgreSQL ${PG_MAJOR} data already exists in ${PGDATA}; nothing was copied." >&2
  exit 1
fi

initdb --username="${POSTGRES_USER}" --pwfile=<(printf '%s\n' "${POSTGRES_PASSWORD}") > /dev/null
printf '%s\n' 'host all all all scram-sha-256' >> "${PGDATA}/pg_hba.conf"
pg_ctl --pgdata="${PGDATA}" --options="-c listen_addresses=''" --silent --wait start

errors=$(mktemp)
expected="ERROR:  role \"${POSTGRES_USER}\" already exists"
copied=false
if PGPASSWORD="${POSTGRES_PASSWORD}" pg_dumpall --host db-16 --username "${POSTGRES_USER}" \
  | psql --no-psqlrc --quiet --username "${POSTGRES_USER}" --dbname postgres > /dev/null 2> "${errors}"; then
  unexpected=$(grep 'ERROR:' "${errors}" | grep -Fv "${expected}" || true)
  if [ -z "${unexpected}" ]; then
    copied=true
  fi
fi

pg_ctl --pgdata="${PGDATA}" --mode=fast --silent --wait stop

if [ "${copied}" != true ]; then
  cat "${errors}" >&2
  rm -rf "${PGDATA:?}"
  printf '%s\n' "The copy from PostgreSQL 16 failed; ${PGDATA} was removed, so the upgrade can run again." >&2
  exit 1
fi

printf '%s\n' \
  "PostgreSQL 16 data is copied into PostgreSQL ${PG_MAJOR} at ${PGDATA}." \
  "Stop the PostgreSQL 16 container with docker compose --profile upgrade down, then start SonarQube with docker compose up." \
  "The postgresql_data volume still holds the PostgreSQL 16 data; remove it once SonarQube shows your projects."
