-- Audit log written by the n8n workflow automation/n8n/workflows/venue-events.json.
-- event_id is the primary key: a repeated venue.changed event (at-least-once delivery) is ignored.
CREATE TABLE IF NOT EXISTS venue_event_audit (
    event_id    UUID PRIMARY KEY,
    event_type  VARCHAR(40)  NOT NULL,
    venue_id    UUID         NOT NULL,
    occurred_at TIMESTAMPTZ  NOT NULL,
    received_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    summary     VARCHAR(300) NOT NULL,
    payload     JSONB        NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_venue_event_audit_venue ON venue_event_audit (venue_id, occurred_at);

-- WF3 user onboarding (automation/n8n/workflows/user-onboarding.json): one row per user created in auth.
-- user_id is unique: a repeated user.created event (at-least-once delivery) is ignored.
CREATE TABLE IF NOT EXISTS user_onboarding (
    event_id        UUID         NOT NULL,
    user_id         UUID         PRIMARY KEY,
    email           VARCHAR(254) NOT NULL,
    full_name       VARCHAR(200) NOT NULL,
    roles           VARCHAR(200) NOT NULL,
    registered_at   TIMESTAMPTZ  NOT NULL,
    received_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    welcome_message TEXT         NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_user_onboarding_email ON user_onboarding (email);

-- WF4 health monitor (automation/n8n/workflows/health-monitor.json): one row per service and minute.
CREATE TABLE IF NOT EXISTS service_health (
    checked_at  TIMESTAMPTZ  NOT NULL,
    service     VARCHAR(40)  NOT NULL,
    status      VARCHAR(10)  NOT NULL CHECK (status IN ('UP', 'DOWN')),
    http_status INTEGER,
    detail      VARCHAR(300),
    PRIMARY KEY (checked_at, service)
);

CREATE INDEX IF NOT EXISTS idx_service_health_latest ON service_health (service, checked_at DESC);

-- WF1 alert dispatch (automation/n8n/workflows/alert-dispatch.json): one row per alert the notification
-- service hands over. alert_id is unique: a retried call from the notification service is stored once.
CREATE TABLE IF NOT EXISTS alert_dispatch (
    alert_id    UUID         PRIMARY KEY,
    venue_id    UUID         NOT NULL,
    severity    VARCHAR(20)  NOT NULL,
    title       VARCHAR(200) NOT NULL,
    body        TEXT         NOT NULL,
    recipients  JSONB        NOT NULL,
    received_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_alert_dispatch_venue ON alert_dispatch (venue_id, received_at DESC);
