# LibraryHub logging

The apps emit ECS JSON to rotating local files and keep human-readable terminal output. Filebeat reads files under the
repository root and each service's logs directory. It uses mutual TLS to send application events to Logstash. Logstash
passes an explicit list of fields to Elasticsearch over verified HTTPS. Kibana reads that index through its own system
account. Docker socket access is unnecessary.

## Start and stop

Use the repository root and a current Docker Compose plugin with include support. Docker Desktop on Apple silicon is the
tested environment. For a Vault-managed installation, start and unseal Vault first. Run the following on every logging
startup. Plain Compose up alone reuses local files without checking Vault.

```sh
./infrastructure/observability/start.sh
docker compose --profile observability ps -a
```

The elastic-setup and dashboard-setup jobs should exit with code 0. Allow time for both web services to become healthy.
The four long-running logging containers have a combined memory limit of 5 GiB. Startup jobs use additional memory.
Running the apps from IntelliJ avoids allocating JVM memory inside Docker.

- Plain `docker compose up -d` starts the two Postgres databases, Redis and RabbitMQ on a fresh start. Vault still needs
  to be started and unsealed for the applications.
- `docker compose --profile apps --profile observability up -d --build` enables both containerized applications and
  logging. Supply AppRole variables as described in the root README. Unseal Vault before starting the apps.
- A subsequent plain start leaves the optional containers running. To release their memory without stopping Vault,
  databases or applications, use the command below.

```sh
docker compose --profile observability stop filebeat logstash kibana elasticsearch
```

## Sign in

Open https://localhost:5601 and use the read-only account **libraryhub**. Copy the local password on macOS without
displaying it.

```sh
tr -d '\n' < infrastructure/observability/.runtime/viewer | pbcopy
```

Clear the clipboard after signing in. The development CA is private. Before trusting the site, compare the browser's
certificate SHA-256 fingerprint against this command. Keep the CA private key outside all trust stores. Do not globally
disable certificate validation.

```sh
openssl x509 -in infrastructure/observability/.runtime/kibana.crt -noout -fingerprint -sha256
```

Select **Dashboards → LibraryHub • Service activity**. The panels show request volume, HTTP errors, received messages,
p95 latency by route, recent failures and an event timeline. Under Discover select the LibraryHub data view. Use a time
range that includes your request. For example, send a request and then search for `correlation_id : "catalog-check-1"`
in Discover.

```sh
curl -i -H 'X-Correlation-ID: catalog-check-1' http://localhost:8082/api/books
```

For a cross-service check, borrow a book with an authenticated account and search for the response's X-Correlation-ID.
Both the publish attempt and consumer receipt should appear. Receipt alone does not prove that a database transaction
committed.

## Credentials and local Vault

The local account files are elastic (administrator), kibana (kibana_system), writer (lh_writer) and viewer (libraryhub).
Only the setup jobs and Elasticsearch receive the admin credential. The applications need no Elastic credentials.
Private files are ignored by Git. Individual files have container-readable permissions inside a host directory with
mode 700. Use only on a trusted development machine.

For a fresh local installation without Vault, run `./infrastructure/observability/prepare.sh --local` then
`docker compose --profile observability up -d`. Never regenerate credentials for an existing data volume. To migrate,
copy the existing 64-character lowercase hex strings into KV v2 under `secret/libraryhub/local/observability/` using
this mapping.

| Path suffix   | Vault key → local file                                                                            |
|---------------|---------------------------------------------------------------------------------------------------|
| elasticsearch | ELASTIC_PASSWORD → elastic, VIEWER_PASSWORD → viewer                                              |
| kibana        | KIBANA_PASSWORD → kibana, SESSION_KEY → session, SAVED_KEY → savedobjects, REPORT_KEY → reporting |
| logstash      | WRITER_PASSWORD → writer                                                                          |

Give the dedicated observability AppRole read access only to these three exact paths under
`secret/data/libraryhub/local/observability/`. Put OBSERVABILITY_ROLE_ID and OBSERVABILITY_SECRET_ID in the Git-ignored
root .env (mode 600), one unquoted NAME=value per line. Replace the SecretID when it expires (seven days for this role).
Keep both values private.

The startup script runs `./infrastructure/observability/prepare.sh --vault` before Compose up. This requires Ruby and
OpenSSL. The one-shot Agent uses private temporary files and the local Docker network (HTTP, trusted development only).
Preparation checks all seven values before installing missing files. A mismatch stops startup. Check Vault against your
backup before retrying. This does not rotate credentials. Local plaintext runtime copies remain for container mounts.
TLS keys stay local. Running prepare.sh alone selects Vault when the AppRole entries or .runtime/.vault-managed marker
are present.

Keep the original .runtime directory across restarts. Deleting it while retaining Elasticsearch data can break
authentication. Back up the Kibana encryption keys too. Certificate validity is one year. Rerun preparation to replace
expired certificates, then recreate the affected logging containers. For deployment use managed certificates and
workload identity.

## Read a request log

Run the [API smoke test](../../README.md#smoke-test) and look for a line like this in the service console.

```text
HTTP GET /books | status=200 | duration=12ms | correlationId=catalog-check-1
```

Each request has its own entry. Opening Swagger can fetch several assets. Successful documentation requests and
redirects use DEBUG. HTTP 401 and 403 use WARN, 5xx responses use ERROR and other requests use INFO. Filter on
`status_code` to include client errors such as 400 even at INFO.

| What to investigate                                                    | Kibana KQL                                                             |
|------------------------------------------------------------------------|------------------------------------------------------------------------|
| One request across services                                            | `correlation_id : "catalog-check-1"`                                   |
| Unexpected exceptions                                                  | `operation : "request.failed"`                                         |
| Redis revocation checks and writes                                     | `operation : ("redis.denylist.failure" or "redis.revocation.failure")` |
| Scheduled jobs                                                         | `operation : scheduler.*`                                              |
| [Failed publications](../../book-service/OUTBOX.md#inspect-and-replay) | `operation : "outbox.failed"`                                          |

For method timings, temporarily set `LOGGING_LEVEL_AZ_LIBRARYHUB_BOOK=DEBUG` or `LOGGING_LEVEL_AZ_LIBRARYHUB_USER=DEBUG`
in the relevant run configuration and restart that service. Inspect `operation`, `outcome` and `duration_ms`. Remove the
override after troubleshooting.

## Retention and troubleshooting

- Each app rolls files at 10 MB or daily, with seven days of history and a 100 MB archive cap. The active file is
  additional. Filebeat keeps its registry and up to 256 MB of disk queue. Logstash has a 256 MB persistent queue.
  Extended outages can outlast the retained source files.
- Elasticsearch rolls over a nonempty index at one day or 256 MB per primary shard, then schedules deletion seven days
  after rollover. The earliest events can remain almost eight days plus lifecycle polling time. Rollover limits
  individual shards, not total Elasticsearch disk use. Monitor Docker disk usage.
- Filebeat ships only structured operation records. Logstash discards raw messages, stack traces and unknown fields.
  Local framework logs still require protection. Never put credentials in correlation IDs. Only 1–64 ASCII letters,
  digits, underscores and hyphens are accepted.
- If no events appear, confirm both services were restarted after the change. Check
  `docker compose --profile observability logs --tail 40 filebeat logstash`. The app working directory must be its
  module or repository root unless you explicitly mount a custom LIBRARYHUB_LOG_DIR.
- Use `docker compose --profile observability logs elastic-setup dashboard-setup` for provisioning failures. The
  dashboard installer preserves an existing dashboard of the same name. Pipeline edits require restarting Logstash.
  Never use a volume-removing teardown on this project to troubleshoot logging.

## Updating an existing dashboard

The ten panels include outbox failures and retries, Redis failures, scheduler activity and exceptions by type. Normal
setup preserves existing dashboards. After applying the new Elasticsearch mappings and restarting Logstash, copy the
LibraryHub dashboard ID from its Kibana URL. Save a copy of any local panel edits first. The following optional command
replaces the selected dashboard with the repository definition.

```sh
docker compose --profile observability run --rm --no-deps -e LIBRARYHUB_DASHBOARD_ID=your-dashboard-id dashboard-setup
```

Follow a delivery using `event_id`. The `borrow.event.received` count includes redeliveries. Use
`borrow.event.committed` to find successful history changes and `borrow.event.failed` for failures. Service method
timings and duplicate deliveries require DEBUG logging. Search by `operation` or `correlation_id` instead of raw log
text.
