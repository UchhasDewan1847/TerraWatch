#!/bin/sh
# Checks everything in this folder without starting it or needing an account.
# Needs terraform and docker. Without terraform it uses its Docker image.
set -eu
cd "$(dirname "$0")/.."

if ! command -v terraform > /dev/null; then
	terraform() { docker run --rm -v "$PWD:/work" -w /work hashicorp/terraform:1.17.3 "$@"; }
fi

echo "== Scripts"
for script in infra/check.sh infra/server/*.sh infra/postgres/*.sh infra/aws/*.sh ml/*.sh; do bash -n "$script"; done

echo "== Alert rules"
docker run --rm -v "$PWD/infra/monitoring:/rules:ro" -w /rules --entrypoint promtool prom/prometheus:v3.17.0 test rules alerts_test.yml

echo "== Compose files"
docker compose -f compose.yaml -f compose.monitoring.yaml config --quiet

echo "== Kubernetes files"
for folder in infra/kubernetes/base infra/kubernetes/local; do
	docker run --rm -v "$PWD:/work:ro" -w /work registry.k8s.io/kustomize/kustomize:v5.8.1 build $folder > /dev/null
done

echo "== AWS"
terraform -chdir=infra/aws fmt -check
terraform -chdir=infra/aws init -backend=false -input=false > /dev/null
terraform -chdir=infra/aws validate
terraform -chdir=infra/aws test
