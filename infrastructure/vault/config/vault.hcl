# Local development only. Docker publishes the API on host loopback.
ui            = true
disable_mlock = true

storage "raft" {
  path    = "/vault/file"
  node_id = "libraryhub-1"
}

listener "tcp" {
  address     = "0.0.0.0:8200"
  tls_disable = true
}

api_addr     = "http://vault:8200"
cluster_addr = "https://vault:8201"
