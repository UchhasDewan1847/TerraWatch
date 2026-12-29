#!/bin/sh
# Gives each service a database and a user of its own, so no service can read the data of
# another. Safe to run again: it only creates what is missing.
set -eu

NOTIFICATION_PASSWORD=${NOTIFICATION_PASSWORD:-terrawatch_notification}
ASSISTANT_PASSWORD=${ASSISTANT_PASSWORD:-terrawatch_assistant}

for service in notification assistant; do
	case $service in
		notification) password=$NOTIFICATION_PASSWORD ;;
		assistant) password=$ASSISTANT_PASSWORD ;;
	esac
	name="terrawatch_$service"
	if [ -z "$(psql -Atc "select 1 from pg_roles where rolname = '$name'")" ]; then
		psql -qc "create role $name login"
	fi
	psql -qc "alter role $name password '$password'"
	if [ -z "$(psql -Atc "select 1 from pg_database where datname = '$name'")" ]; then
		psql -qc "create database $name owner $name"
	fi
	psql -qc "revoke connect on database $name from public"
done
psql -qc "revoke connect on database terrawatch from public"

# Only an administrator may install this
psql -qd terrawatch_assistant -c "set client_min_messages = warning; create extension if not exists vector"
