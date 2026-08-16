#!/bin/sh
# Runs once, on first boot of a fresh volume, after 01-create-tenant-db.sql.
#
# Creates the database owned by THIS service (distinct from Fineract's own
# schemas). Fineract remains the system of record for balances; this database
# only records what we asked Fineract to do, so an interrupted onboarding can be
# resumed instead of replayed.
#
# The app connects as its own least-privilege role rather than reusing the
# superuser that Fineract's Liquibase migrations run as.
set -e

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-EOSQL
    CREATE ROLE "${APP_DB_USER}" LOGIN PASSWORD '${APP_DB_PASSWORD}';
    CREATE DATABASE "${APP_DB_NAME}" OWNER "${APP_DB_USER}";
EOSQL

echo "created database ${APP_DB_NAME} owned by ${APP_DB_USER}"
