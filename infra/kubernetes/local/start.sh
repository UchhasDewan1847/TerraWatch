#!/bin/sh
# Runs the website, the gateway and two copies of core in the Kubernetes of OrbStack:
# start.sh        then open http://localhost
# start.sh stop   removes it again and switches Kubernetes off
set -eu
cd "$(dirname "$0")/../../.."
kube() { kubectl --context orbstack "$@"; }

if [ "${1:-}" = stop ]; then
	kube delete namespace terrawatch --ignore-not-found
	orb stop k8s
	orb config set k8s.enable false
	docker compose stop # restarting Docker wakes some of them up
	exit 0
fi

key=infra/kubernetes/local/jwt.key
[ -s $key ] || openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 2> /dev/null | grep -v -- ----- | tr -d '\n' > $key

docker compose build --quiet gateway core postgres
docker build --quiet --tag terrawatch-web frontend
orb start k8s
# The services in Docker would do the same work twice, and there is no memory for both
docker compose stop gateway core ingestion notification assistant ml
docker compose up -d --wait postgres rabbitmq redis mongodb mailpit
docker compose up -d kafka databases

kube apply -k infra/kubernetes/local
kube -n terrawatch rollout status deployment/core --timeout=5m
kube -n terrawatch rollout status deployment/gateway --timeout=2m
kube -n terrawatch get pods
echo "Open http://localhost"
