#!/bin/sh
# Replaces all data with a backup: restore.sh <file>
# A backup that nobody has ever restored is only a hope, so practise this.
. "$(dirname "$0")/common.sh"

file=$1
version=$(current)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
tar -xzf "$file" -C "$work"

databases="terrawatch terrawatch_notification terrawatch_assistant"
sql() { compose "$version" exec -T postgres psql -U terrawatch -d postgres -v ON_ERROR_STOP=1 -q "$@"; }

# First load everything beside the current data. If the file is damaged, nothing has changed
for database in $databases; do
	say "Loading $database"
	sql -c "drop database if exists ${database}_new" -c "create database ${database}_new owner $database" \
		-c "revoke connect on database ${database}_new from public"
	compose "$version" exec -T postgres pg_restore -U terrawatch -d "${database}_new" --exit-on-error < "$work/$database.dump"
done

say "Stopping the services"
compose "$version" stop core ingestion notification assistant > /dev/null 2>&1
# The replaced data stays as *_old until the next restore, in case this was the wrong file
for database in $databases; do
	sql -c "drop database if exists ${database}_old"
	sql -c "select pg_terminate_backend(pid) from pg_stat_activity where datname = '$database'" > /dev/null
	sql -c "begin" -c "alter database $database rename to ${database}_old" \
		-c "alter database ${database}_new rename to $database" -c "commit"
done
say "Restoring chat messages and original earthquakes"
compose "$version" exec -T mongodb sh -c \
	'mongorestore --quiet --archive --drop -u terrawatch -p "$MONGO_INITDB_ROOT_PASSWORD" --authenticationDatabase admin' < "$work/mongodb.archive"
say "Starting the services"
compose "$version" up -d --wait 2>&1 | tail -n 1
say "Done"
