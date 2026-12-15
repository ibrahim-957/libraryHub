#!/bin/sh
# Run inventory and cache tests against disposable PostgreSQL and Redis instances.
set -eu
cd "$(dirname "$0")"
POSTGRES_PASSWORD=$(openssl rand -hex 24)
export POSTGRES_PASSWORD
id=$(docker run --rm -d -e POSTGRES_PASSWORD -p 127.0.0.1::5432 postgres:16)
trap 'docker stop -t 1 "$id" ${redis_id:+"$redis_id"} >/dev/null' EXIT
redis_id=$(docker run --rm -d -p 127.0.0.1::6379 redis:7)
CACHE_TEST_PORT=$(docker port "$redis_id" 6379/tcp | cut -d: -f2)
export CACHE_TEST_PORT
RETURN_TEST_PORT=$(docker port "$id" 5432/tcp | cut -d: -f2)
export RETURN_TEST_PORT
for attempt in $(seq 1 30); do
    docker exec "$id" pg_isready -h 127.0.0.1 -U postgres >/dev/null && break
    sleep 1
done
./gradlew test bootJar --rerun-tasks "$@"
