#!/bin/sh
# Saves all databases in one file: backup.sh [name]
# Copies it to S3 if there is a bucket. Kafka and Redis hold nothing that we cannot get again.
. "$(dirname "$0")/common.sh"

version=$(current)
. "$SETTINGS"
name=$(date -u +%Y%m%dT%H%M%SZ)-${1:-daily}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$HOME_DIR/backups"

for database in terrawatch terrawatch_notification terrawatch_assistant; do
	compose "$version" exec -T postgres pg_dump -U terrawatch -Fc "$database" > "$work/$database.dump"
done
compose "$version" exec -T mongodb sh -c \
	'mongodump --quiet --archive --db terrawatch -u terrawatch -p "$MONGO_INITDB_ROOT_PASSWORD" --authenticationDatabase admin' > "$work/mongodb.archive"
tar -czf "$HOME_DIR/backups/$name.tar.gz" -C "$work" .

if [ -n "${BUCKET:-}" ]; then
	aws s3 cp --only-show-errors "$HOME_DIR/backups/$name.tar.gz" "s3://$BUCKET/backups/$name.tar.gz"
fi
# Keep the last five here. The bucket keeps them for 30 days
ls -1t "$HOME_DIR"/backups/*.tar.gz | tail -n +6 | xargs -r rm --
say "Saved $name ($(du -h "$HOME_DIR/backups/$name.tar.gz" | cut -f1))"
