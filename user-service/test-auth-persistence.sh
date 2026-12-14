#!/bin/sh
# Run from user-service. Use an ephemeral database, never the application database.
set -eu
cd "$(dirname "$0")"
export POSTGRES_PASSWORD="$(openssl rand -hex 24)"
id=$(docker run --rm -d -e POSTGRES_PASSWORD -p 127.0.0.1::5432 postgres:16)
trap 'docker stop -t 1 "$id" >/dev/null' EXIT
port=$(docker port "$id" 5432/tcp | cut -d: -f2)
for attempt in $(seq 1 30); do
    docker exec "$id" pg_isready -h 127.0.0.1 -U postgres >/dev/null && break
    sleep 1
done
export AUTH_TEST_PORT="$port"
./gradlew test --tests '*AuthPersistenceSpec' --rerun-tasks "$@"
