#!/bin/sh
# Builds and uploads every image: build-images.sh <registry> <version>
set -eu
registry=$1
version=$2
cd "$(dirname "$0")/../.."

build() {
	name=$1
	shift
	echo "== $name"
	docker build --quiet --tag "$registry/terrawatch-$name:$version" "$@"
	docker push --quiet "$registry/terrawatch-$name:$version"
}

for service in gateway core ingestion notification assistant; do
	build "$service" --target "$service" backend
done
build web frontend
build ml ml
build postgres infra/postgres
