#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
./infrastructure/observability/prepare.sh --vault
exec docker compose --profile observability up -d
