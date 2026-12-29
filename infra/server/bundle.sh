#!/bin/sh
# Packs what a server needs besides the images: bundle.sh <target file>
set -eu
cd "$(dirname "$0")/../.."
tar -czf "$1" compose.yaml compose.monitoring.yaml compose.prod.yaml infra/postgres/create-databases.sh infra/monitoring infra/server
