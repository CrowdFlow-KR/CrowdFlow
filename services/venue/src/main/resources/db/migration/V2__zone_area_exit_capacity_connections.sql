-- RF-08: zones have an area in m² (density = people / area).
-- Existing zones get 1 m² so the column can be NOT NULL; they must be edited with the real area.
ALTER TABLE zones ADD COLUMN area_m2 DOUBLE PRECISION NOT NULL DEFAULT 1 CHECK (area_m2 > 0);
ALTER TABLE zones ALTER COLUMN area_m2 DROP DEFAULT;

-- RF-09: exits are measured by how many people go through per minute, not by width.
-- About 1.3 people per minute per cm of width (fire-code rule of thumb) for existing exits.
ALTER TABLE exits ADD COLUMN capacity_per_minute INTEGER CHECK (capacity_per_minute > 0);
UPDATE exits SET capacity_per_minute = greatest(1, round(width_cm * 1.3));
ALTER TABLE exits ALTER COLUMN capacity_per_minute SET NOT NULL;
ALTER TABLE exits DROP COLUMN width_cm;

-- RF-10: zones connected as a graph. A connection works both ways, so A-B and B-A are the same one.
CREATE TABLE zone_connections (
    id           UUID PRIMARY KEY,
    venue_id     UUID             NOT NULL REFERENCES venues (id),
    from_zone_id UUID             NOT NULL REFERENCES zones (id),
    to_zone_id   UUID             NOT NULL REFERENCES zones (id),
    distance_m   DOUBLE PRECISION NOT NULL CHECK (distance_m > 0),
    width_m      DOUBLE PRECISION NOT NULL CHECK (width_m > 0),
    CHECK (from_zone_id <> to_zone_id)
);
CREATE UNIQUE INDEX uq_zone_connections_pair
    ON zone_connections (venue_id, least(from_zone_id, to_zone_id), greatest(from_zone_id, to_zone_id));
CREATE INDEX idx_zone_connections_venue ON zone_connections (venue_id);
