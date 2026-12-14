#!/bin/sh
# Create local TLS material once. Keep the directory private, including on Docker Desktop.
set -eu
cd "$(dirname "$0")"
umask 077
mkdir -p .runtime
chmod 700 .runtime
cd .runtime
if [ "${1:-}" = "--vault" ]; then
  : "${VAULT_TOKEN:?Set a scoped, read-only token for the observability KV path}"
  # Optional, read-only operator token. No app role may read this path.
  printf 'X-Vault-Token: %s\n' "$VAULT_TOKEN" |
    curl -fsS --noproxy '*' -H @- http://127.0.0.1:8200/v1/secret/data/libraryhub/local/observability |
    ruby -rjson -e '
      values=JSON.parse(STDIN.read).fetch("data").fetch("data")
      %w[elastic kibana writer viewer].each do |name|
        value=values.fetch(name)
        abort("Expected a hex secret of 64 characters") unless value.match?(/\A[0-9a-f]{64}\z/)
        abort("Local credential mismatch: #{name}") if File.exist?(name) && File.read(name).strip!=value
      end
      %w[elastic kibana writer viewer].each {|k| File.write(k,values[k]+"\n") unless File.exist?(k)}'
  unset VAULT_TOKEN
fi
for name in elastic kibana writer viewer session savedobjects reporting; do
  [ -s "$name" ] || openssl rand -hex 32 > "$name"
done
if [ ! -s ca.crt ]; then
  openssl req -x509 -newkey rsa:3072 -nodes -days 1825 -subj '/CN=LibraryHub development CA' \
    -keyout ca.key -out ca.crt -config /dev/stdin <<'CFG'
[req]
distinguished_name=dn
x509_extensions=ext
[dn]
[ext]
basicConstraints=critical,CA:TRUE
keyUsage=critical,keyCertSign,cRLSign
CFG
fi
for name in elasticsearch kibana logstash filebeat; do
  if [ ! -s "$name.crt" ] || ! openssl verify -CAfile ca.crt "$name.crt" >/dev/null 2>&1; then
    openssl req -newkey rsa:2048 -nodes -subj "/CN=$name" -keyout temp.key -out temp.csr
    openssl pkcs8 -topk8 -nocrypt -in temp.key -out "$name.key"
    rm temp.key
    purpose=serverAuth
    san="DNS:$name"
    case "$name" in
      filebeat) purpose=clientAuth ;;
      elasticsearch) purpose=serverAuth,clientAuth; san="$san,DNS:localhost,IP:127.0.0.1" ;;
      kibana) san="$san,DNS:localhost,IP:127.0.0.1" ;;
    esac
    printf 'basicConstraints=CA:FALSE\nsubjectAltName=%s\nextendedKeyUsage=%s\n' "$san" "$purpose" > ext
    openssl x509 -req -in temp.csr -CA ca.crt -CAkey ca.key -CAcreateserial -days 365 -sha256 -extfile ext -out "$name.crt"
    rm temp.csr ext
  fi
done
# Only individually mounted files need to be readable by container UIDs.
chmod 644 *.crt elasticsearch.key kibana.key filebeat.key logstash.key elastic kibana writer session savedobjects reporting
chmod 600 ca.key
chmod 644 viewer
chmod 640 elastic
