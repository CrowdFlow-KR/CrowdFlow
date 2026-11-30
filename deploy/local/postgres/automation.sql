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
