#!/bin/sh
# Create local TLS material once. Keep the directory private, including on Docker Desktop.
set -eu
cd "$(dirname "$0")"
umask 077
mkdir -p .runtime
chmod 700 .runtime
cd .runtime
root=$(cd ../../.. && pwd)
case "${1:-}" in
  --vault) mode=vault ;;
  --local) mode=local ;;
  '') mode=local
      if grep -q '^OBSERVABILITY_' "$root/.env" 2>/dev/null || [ -f .vault-managed ]; then mode=vault; fi ;;
  *) echo 'Usage: prepare.sh [--vault|--local]' >&2; exit 1 ;;
esac
if [ "$mode" = vault ]; then
  stage=$(mktemp -d "$PWD/.agent.XXXXXXXX")
  trap 'rm -rf "$stage"' EXIT
  trap 'exit 1' INT TERM HUP
  ruby - "$root/.env" "$stage" <<'RUBY'
env, stage = ARGV
lines = File.readlines(env, chomp: true)
%w[role secret].each do |name|
  key = "OBSERVABILITY_#{name.upcase}_ID"
  entries = lines.select { |l| l.start_with?(key + "=") }
  value = entries.first.to_s.split("=", 2).last
  abort "Expected one unquoted UUID for #{key}" unless entries.size == 1 && value =~ /\A[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}\z/i
  File.write(File.join(stage, name), value)
end
RUBY
  (cd "$root" && docker compose run --rm -T --no-deps --user "$(id -u):$(id -g)" -v "$stage:/stage" observability-agent)
  ruby - "$stage" <<'RUBY'
names = %w[elastic kibana writer viewer session savedobjects reporting]
names.each do |name|
  value = File.read(File.join(ARGV.first, name)).chomp
  abort "Invalid Vault value for #{name}" unless value =~ /\A[0-9a-f]{64}\z/
  abort "Local credential mismatch: #{name}" if File.exist?(name) && File.read(name).chomp != value
end
names.each do |name|
  File.rename(File.join(ARGV.first, name), name) unless File.exist?(name)
end
puts "Verified all seven Vault values. Existing credentials preserved."
RUBY
  touch .vault-managed
else
  for name in elastic kibana writer viewer session savedobjects reporting; do
    [ -s "$name" ] || openssl rand -hex 32 > "$name"
  done
fi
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
