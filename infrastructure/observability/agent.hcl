exit_after_auth = true
vault {
  address = "http://vault:8200"
}
auto_auth {
  method "approle" {
    config = {
      role_id_file_path   = "/stage/role"
      secret_id_file_path = "/stage/secret"
    }
  }
}
template_config {
  exit_on_retry_failure = true
}
template {
  destination          = "/stage/elastic"
  perms                = "0600"
  error_on_missing_key = true
  contents             = <<EOT
{{ with secret "secret/data/libraryhub/local/observability/elasticsearch" }}{{ .Data.data.ELASTIC_PASSWORD }}{{ end }}
EOT
}
template {
  destination          = "/stage/viewer"
  perms                = "0600"
  error_on_missing_key = true
  contents             = <<EOT
{{ with secret "secret/data/libraryhub/local/observability/elasticsearch" }}{{ .Data.data.VIEWER_PASSWORD }}{{ end }}
EOT
}
template {
  destination          = "/stage/writer"
  perms                = "0600"
  error_on_missing_key = true
  contents             = <<EOT
{{ with secret "secret/data/libraryhub/local/observability/logstash" }}{{ .Data.data.WRITER_PASSWORD }}{{ end }}
EOT
}
template {
  destination          = "/stage/kibana"
  perms                = "0600"
  error_on_missing_key = true
  contents             = <<EOT
{{ with secret "secret/data/libraryhub/local/observability/kibana" }}{{ .Data.data.KIBANA_PASSWORD }}{{ end }}
EOT
}
template {
  destination          = "/stage/session"
  perms                = "0600"
  error_on_missing_key = true
  contents             = <<EOT
{{ with secret "secret/data/libraryhub/local/observability/kibana" }}{{ .Data.data.SESSION_KEY }}{{ end }}
EOT
}
template {
  destination          = "/stage/savedobjects"
  perms                = "0600"
  error_on_missing_key = true
  contents             = <<EOT
{{ with secret "secret/data/libraryhub/local/observability/kibana" }}{{ .Data.data.SAVED_KEY }}{{ end }}
EOT
}
template {
  destination          = "/stage/reporting"
  perms                = "0600"
  error_on_missing_key = true
  contents             = <<EOT
{{ with secret "secret/data/libraryhub/local/observability/kibana" }}{{ .Data.data.REPORT_KEY }}{{ end }}
EOT
}
