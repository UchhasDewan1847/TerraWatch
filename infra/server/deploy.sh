#!/bin/sh
# Installs one version on this server: deploy.sh <version>
# Makes a backup first, and returns to the previous version if the new one does not work.
. "$(dirname "$0")/common.sh"

version=$1
case $version in *[!a-zA-Z0-9._-]* | "" | .*) echo "Bad version" >&2; exit 1 ;; esac
exec 9> "$HOME_DIR/deploy.lock"
if command -v flock > /dev/null; then flock -n 9 || { echo "Another deployment is running" >&2; exit 1; }; fi

secret() { grep -q "^$1=" "$SECRETS" || echo "$1=$2" >> "$SECRETS"; }
random() { openssl rand -hex 24; }

touch "$SECRETS" "$EXTRAS"
for name in POSTGRES_PASSWORD NOTIFICATION_DB_PASSWORD ASSISTANT_DB_PASSWORD RABBITMQ_PASSWORD \
	MONGODB_PASSWORD REDIS_PASSWORD INTERNAL_KEY PLATFORM_ADMIN_PASSWORD GRAFANA_PASSWORD; do
	secret "$name" "$(random)"
done
secret JWT_PRIVATE_KEY "$(openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 2> /dev/null | grep -v -- ----- | tr -d '\n')"

. "$SETTINGS"
case $REGISTRY in
	*.amazonaws.com)
		aws ecr get-login-password | docker login --username AWS --password-stdin "$REGISTRY" 2> /dev/null
		# For example the key for Claude: aws ssm put-parameter --name /terrawatch/ANTHROPIC_API_KEY ...
		aws ssm get-parameters-by-path --path /terrawatch/ --with-decryption \
			--query 'Parameters[].[Name,Value]' --output text |
			sed -E "s#^/terrawatch/([A-Z_]+)[[:space:]]+(.*)#\1='\2'#" > "$EXTRAS"
		;;
esac

# The new version must also work when this script is stopped half way, so nothing is
# switched off before everything is here
say "Loading version $version"
compose "$version" pull --quiet 2>&1 | grep -v Pull || true

previous=$(current)
if [ -n "$previous" ]; then
	say "Backup"
	"$(dirname "$0")/backup.sh" "before-$version"
fi

works() {
	if ! output=$(compose "$1" up -d --wait --wait-timeout 300 --remove-orphans --quiet-pull 2>&1); then
		echo "$output" | tail -n 3
		return 1
	fi
	# Through the front door, as visitors come. -k: a new certificate can take a minute
	curl -fsSk --retry 10 --retry-delay 3 --retry-all-errors --max-time 20 -o /dev/null 2> /dev/null "$CHECK_URL/api/v1/earthquakes?size=1"
}

say "Starting version $version"
if works "$version"; then
	echo "$version" > "$HOME_DIR/current"
	say "Version $version is running"
	docker image prune -af --filter "until=168h" > /dev/null || true
	exit 0
fi

say "Version $version does not work"
compose "$version" ps --format '{{.Service}} {{.Status}}' || true
compose "$version" logs --tail 200 core notification gateway 2>&1 | grep -E "WARN|ERROR" | tail -n 20 || true
if [ -n "$previous" ]; then
	say "Returning to version $previous"
	works "$previous" && say "Version $previous is running again"
fi
exit 1
