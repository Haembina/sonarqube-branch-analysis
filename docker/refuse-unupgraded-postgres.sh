#!/usr/bin/env bash

set -euo pipefail

if [ -s /var/lib/postgresql-16/PG_VERSION ] && [ ! -s "${PGDATA}/PG_VERSION" ]; then
  printf '%s\n' \
    "The postgresql_data volume holds PostgreSQL 16 data that PostgreSQL ${PG_MAJOR} has not copied yet." \
    "Copy it first: docker compose --profile upgrade run --rm db-upgrade" >&2
  exit 1
fi

exec docker-entrypoint.sh "$@"
