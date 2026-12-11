-- Where the alerts of a venue are sent (RF-28). venue_id NULL = every venue.
CREATE TABLE notification_channels (
    id         UUID PRIMARY KEY,
    venue_id   UUID,
    type       VARCHAR(20)  NOT NULL,
    target     VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_channel UNIQUE NULLS NOT DISTINCT (venue_id, type, target)
);

-- Delivery log, one row per alert: alert_id as the key makes the Kafka consumer idempotent.
CREATE TABLE deliveries (
    alert_id    UUID PRIMARY KEY,
    venue_id    UUID         NOT NULL,
    title       VARCHAR(200) NOT NULL,
    body        TEXT         NOT NULL,
    severity    VARCHAR(20)  NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    channels    INT          NOT NULL,
    attempts    INT          NOT NULL,
    last_error  VARCHAR(500),
    received_at TIMESTAMPTZ  NOT NULL,
    finished_at TIMESTAMPTZ
);

CREATE INDEX idx_deliveries_venue ON deliveries (venue_id, received_at DESC);
