#!/bin/bash
set -euo pipefail
api() {
  curl --silent --show-error --fail-with-body --cacert /run/ca.crt \
    --config <(printf 'user = "elastic:%s"\n' "$(cat /run/elastic)") \
    -H 'kbn-xsrf: true' -H 'Content-Type: application/json' "https://kibana:5601/api/$1" "${@:2}"
}
if ! api data_views/data_view/libraryhub-logs >/dev/null; then
  api data_views/data_view -d '{"data_view":{"id":"libraryhub-logs","title":"libraryhub-logs","name":"LibraryHub","timeFieldName":"@timestamp"}}' >/dev/null
fi
# Replacing a dashboard is opt-in because Kibana replaces all its panels.
if [[ -n ${LIBRARYHUB_DASHBOARD_ID:-} ]]; then
  [[ $LIBRARYHUB_DASHBOARD_ID =~ ^[a-zA-Z0-9_-]+$ ]] || exit 1
  target="dashboards/$LIBRARYHUB_DASHBOARD_ID"
  current=$(api "$target")
  grep -Fq "LibraryHub • Service activity" <<< "$current" || exit 1
  api "$target" -X PUT -d @/dashboard.json >/dev/null
  echo "LibraryHub dashboard updated"
  exit 0
fi
dashboards=$(api 'dashboards?per_page=100')
if ! grep -Fq 'LibraryHub • Service activity' <<< "$dashboards"; then
  api dashboards -d @/dashboard.json >/dev/null
fi
echo 'LibraryHub dashboard and data view ready'
