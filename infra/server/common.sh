# Shared by the scripts in this folder
set -eu
umask 077 # nobody else may read what we create
HOME_DIR=${TERRAWATCH_HOME:-/opt/terrawatch}
SETTINGS=$HOME_DIR/settings.env # written when the server was created
SECRETS=$HOME_DIR/secrets.env   # created here, and never leaves the server
EXTRAS=$HOME_DIR/extras.env     # optional keys from the AWS Parameter Store

say() { echo "$(date -u +%H:%M:%S) $*"; }

# Runs docker compose for one release: compose <version> <arguments>
compose() (
	version=$1
	shift
	cd "$HOME_DIR/releases/$version"
	export VERSION="$version"
	docker compose --env-file "$SETTINGS" --env-file "$SECRETS" --env-file "$EXTRAS" \
		-f compose.yaml -f compose.monitoring.yaml -f compose.prod.yaml "$@"
)

current() { cat "$HOME_DIR/current" 2>/dev/null || true; }
