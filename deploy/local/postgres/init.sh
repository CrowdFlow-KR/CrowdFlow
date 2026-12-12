#!/bin/sh
# Creates one database per domain and the n8n audit table. Safe to run on every start,
# also against an existing volume (docker-entrypoint-initdb.d only runs on an empty one).
set -eu

for db in auth venue notification automation; do
  if ! psql -tAc "SELECT 1 FROM pg_database WHERE datname = '$db'" | grep -q 1; then
    psql -v ON_ERROR_STOP=1 -c "CREATE DATABASE $db"
  fi
done

psql -v ON_ERROR_STOP=1 -d automation -f "$(dirname "$0")/automation.sql"
