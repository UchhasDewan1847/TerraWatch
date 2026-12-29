#!/bin/sh
# Tells the server to install a version, and waits for the result:
# deploy-from-github.sh <server id> <version>
set -eu
server=$1
version=$2

command=$(aws ssm send-command --instance-ids "$server" --document-name terrawatch-deploy \
	--parameters "version=$version" --query Command.CommandId --output text)
echo "Command $command"

result() { aws ssm get-command-invocation --command-id "$command" --instance-id "$server" --query "$1" --output text; }

status=Pending
while :; do
	sleep "${WAIT:-10}"
	status=$(result Status) || continue # right after the start it is not known yet
	case $status in Pending | InProgress | Delayed) ;; *) break ;; esac
done
result StandardOutputContent
result StandardErrorContent >&2
echo "Result: $status"
[ "$status" = Success ]
