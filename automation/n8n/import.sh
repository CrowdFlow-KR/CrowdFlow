#!/bin/sh
# Runs once before n8n starts (service n8n-import in docker-compose.yml).
# Imports the credentials and workflows of this folder and publishes them, so the
# Kafka trigger and the audit webhook are live as soon as n8n is up.
# Running it again overwrites the workflows with the versions in git.
set -eu

# n8n turns SSL on whenever allowUnauthorizedCerts is true, even with ssl=disable.
# So it is only true when SSL is required (RDS, whose CA is not in the image trust store).
if [ "${AUDIT_DB_SSL:-disable}" = "disable" ]; then AUDIT_DB_ALLOW_UNAUTHORIZED=false; else AUDIT_DB_ALLOW_UNAUTHORIZED=true; fi

credentials=/tmp/credentials.json
trap 'rm -f "$credentials"' EXIT

# Secrets come from the environment. n8n encrypts them with N8N_ENCRYPTION_KEY on import.
cat > "$credentials" <<EOF
[
  {
    "id": "CfKafkaLocal0001",
    "name": "CrowdFlow Kafka",
    "type": "kafka",
    "data": { "clientId": "n8n", "brokers": "${KAFKA_BROKERS}", "ssl": false, "authentication": false }
  },
  {
    "id": "CfPostgresAudit1",
    "name": "CrowdFlow audit database",
    "type": "postgres",
    "data": {
      "host": "${AUDIT_DB_HOST}", "port": ${AUDIT_DB_PORT}, "database": "${AUDIT_DB_NAME}",
      "user": "${AUDIT_DB_USER}", "password": "${AUDIT_DB_PASSWORD}",
      "ssl": "${AUDIT_DB_SSL:-disable}", "allowUnauthorizedCerts": ${AUDIT_DB_ALLOW_UNAUTHORIZED:-false}
    }
  }
]
EOF

n8n import:credentials --input="$credentials"
n8n import:workflow --separate --input=/workflows

for id in CfVenueEvents001 CfVenueAudit0001; do
  n8n publish:workflow --id="$id"
done
