CREATE TABLE venues (
    id         UUID PRIMARY KEY,
    name       VARCHAR(120) NOT NULL,
    address    VARCHAR(250),
    capacity   INTEGER      NOT NULL CHECK (capacity > 0),
    created_at TIMESTAMPTZ  NOT NULL
);

CREATE TABLE zones (
    id                      UUID PRIMARY KEY,
    venue_id                UUID         NOT NULL REFERENCES venues (id),
    name                    VARCHAR(120) NOT NULL,
    capacity                INTEGER      NOT NULL CHECK (capacity > 0),
    alert_threshold_percent INTEGER      NOT NULL CHECK (alert_threshold_percent BETWEEN 1 AND 100)
);
CREATE INDEX idx_zones_venue ON zones (venue_id);

CREATE TABLE exits (
    id       UUID PRIMARY KEY,
    venue_id UUID         NOT NULL REFERENCES venues (id),
    zone_id  UUID         NOT NULL REFERENCES zones (id),
    name     VARCHAR(120) NOT NULL,
    width_cm INTEGER      NOT NULL CHECK (width_cm > 0)
);
CREATE INDEX idx_exits_venue ON exits (venue_id);

-- Transactional Outbox for the venue.changed topic
CREATE TABLE outbox_events (
    id           UUID PRIMARY KEY,
    aggregate_id UUID        NOT NULL,
    event_type   VARCHAR(40) NOT NULL,
    payload      JSONB       NOT NULL,
    occurred_at  TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    attempts     INTEGER     NOT NULL DEFAULT 0
);
CREATE INDEX idx_outbox_pending ON outbox_events (occurred_at) WHERE published_at IS NULL;
