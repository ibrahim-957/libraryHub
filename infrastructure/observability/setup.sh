#!/bin/bash
set -euo pipefail
put() {
  curl --silent --show-error --fail-with-body --retry 5 --retry-all-errors \
    --cacert /run/ca.crt --config <(printf 'user = "elastic:%s"\n' "$(cat /run/elastic)") \
    -H 'Content-Type: application/json' -X PUT "https://elasticsearch:9200/$1" --data-binary @-
}
put _security/user/kibana_system/_password <<<"{\"password\":\"$(cat /run/kibana)\"}"
put _security/role/lh_writer <<'JSON'
{"cluster":["monitor"],"indices":[{"names":["libraryhub-logs","libraryhub-logs-*"],"privileges":["create_doc","view_index_metadata"]}]}
JSON
put _security/user/lh_writer <<<"{\"password\":\"$(cat /run/writer)\",\"roles\":[\"lh_writer\"]}"
put _security/role/lh_viewer <<'JSON'
{"indices":[{"names":["libraryhub-logs*"],"privileges":["read","view_index_metadata"]}],
 "applications":[{"application":"kibana-.kibana","privileges":["feature_dashboard.read","feature_discover.read"],"resources":["space:default"]}]}
JSON
put _security/user/libraryhub <<<"{\"password\":\"$(cat /run/viewer)\",\"roles\":[\"lh_viewer\"]}"
put _ilm/policy/libraryhub-week <<'JSON'
{"policy":{"phases":{"hot":{"actions":{"rollover":{"max_primary_shard_size":"256mb","max_age":"1d"}}},
 "delete":{"min_age":"7d","actions":{"delete":{}}}}}}
JSON
put _index_template/libraryhub <<'JSON'
{"index_patterns":["libraryhub-logs-*"],"priority":300,"template":{
 "settings":{"number_of_shards":1,"number_of_replicas":0,"index.lifecycle.name":"libraryhub-week","index.lifecycle.rollover_alias":"libraryhub-logs"},
 "mappings":{"dynamic":false,"properties":{
 "@timestamp":{"type":"date"},"service":{"properties":{"name":{"type":"keyword"}}},
 "log":{"properties":{"level":{"type":"keyword"}}},"message":{"type":"match_only_text"},
 "correlation_id":{"type":"keyword"},"operation":{"type":"keyword"},"duration_ms":{"type":"long"},
 "outcome":{"type":"keyword"},"error_type":{"type":"keyword"},"error_location":{"type":"keyword"},"event_id":{"type":"keyword"},"event_type":{"type":"keyword"},"retry_attempt":{"type":"integer"},"affected_count":{"type":"long"},
 "status_code":{"type":"integer"},"route":{"type":"keyword"},"method":{"type":"keyword"}
 }}}}
JSON
status=$(curl --silent --show-error --cacert /run/ca.crt --config <(printf 'user = "elastic:%s"\n' "$(cat /run/elastic)") -o /dev/null -w '%{http_code}' https://elasticsearch:9200/_alias/libraryhub-logs)
case "$status" in
  404) put libraryhub-logs-000001 <<<'{"aliases":{"libraryhub-logs":{"is_write_index":true}}}' ;;
  200) ;;
  *) exit 1 ;;
esac

# Apply new diagnostic fields to existing indices as well as future rollovers.
put libraryhub-logs/_mapping <<'JSON'
{"properties":{"outcome":{"type":"keyword"},"error_type":{"type":"keyword"},"error_location":{"type":"keyword"},"event_id":{"type":"keyword"},"event_type":{"type":"keyword"},"retry_attempt":{"type":"integer"},"affected_count":{"type":"long"}}}
JSON
