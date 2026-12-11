#!/bin/sh
# Runs once before n8n starts (service n8n-import in docker-compose.yml).
# Imports the credentials and workflows of this folder and publishes them, so the
# Kafka triggers, the schedule and the webhooks are live as soon as n8n is up:
#   alert-dispatch + alert-dispatch-api   WF1 alert dispatch (called by notification)
#   venue-events + venue-audit-api        WF2 venue audit (venue.changed)
#   user-onboarding + user-onboarding-api WF3 user onboarding (user.created)
#   health-monitor + health-monitor-api   WF4 health monitor (every minute)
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

# Environment-specific values go into a copy of the workflows: the health URLs of WF4.
workflows=/tmp/workflows
rm -rf "$workflows" && mkdir -p "$workflows"
for file in /workflows/*.json; do
  sed -e "s|__AUTH_HEALTH_URL__|${AUTH_HEALTH_URL:-http://auth:8081/actuator/health}|g" \
      -e "s|__VENUE_HEALTH_URL__|${VENUE_HEALTH_URL:-http://venue:8082/actuator/health}|g" \
      -e "s|__ALERT_HEALTH_URL__|${ALERT_HEALTH_URL:-http://alert:8084/actuator/health}|g" \
      -e "s|__NOTIFICATION_HEALTH_URL__|${NOTIFICATION_HEALTH_URL:-http://notification:8085/actuator/health}|g" \
      "$file" > "$workflows/$(basename "$file")"
done
n8n import:workflow --separate --input="$workflows"

for id in CfAlertDispatch1 CfAlertDispApi01 CfVenueEvents001 CfVenueAudit0001 CfUserOnboard001 CfUserOnbApi0001 CfHealthMon00001 CfHealthApi00001; do
  n8n publish:workflow --id="$id"
done
