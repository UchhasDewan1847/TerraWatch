#!/bin/sh
# Looks for known critical security holes that have a repair: scan-images.sh <registry> <version>
set -eu
failed=""
for name in gateway core ingestion notification assistant web ml postgres; do
	echo "== $name"
	docker run --rm -v /var/run/docker.sock:/var/run/docker.sock -v trivy-cache:/root/.cache \
		-v "$(cd "$(dirname "$0")" && pwd)/accepted-holes.yaml:/ignore.yaml:ro" aquasec/trivy:0.77.0 \
		image --quiet --scanners vuln --severity CRITICAL --ignore-unfixed --ignorefile /ignore.yaml --exit-code 1 "$1/terrawatch-$name:$2" || failed="$failed $name"
done
[ -z "$failed" ] || { echo "Update these:$failed" >&2; exit 1; }
