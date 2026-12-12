-- Roles of the requirements (RF-04): SUPER_ADMIN, VENUE_ADMIN, EMERGENCY_OPERATOR.
-- Existing users keep equivalent rights: ADMIN -> SUPER_ADMIN, OPERATOR and VIEWER -> EMERGENCY_OPERATOR.
ALTER TABLE user_roles DROP CONSTRAINT IF EXISTS user_roles_role_check;

INSERT INTO user_roles (user_id, role)
SELECT user_id, 'SUPER_ADMIN' FROM user_roles WHERE role = 'ADMIN'
ON CONFLICT DO NOTHING;

INSERT INTO user_roles (user_id, role)
SELECT user_id, 'EMERGENCY_OPERATOR' FROM user_roles WHERE role IN ('OPERATOR', 'VIEWER')
ON CONFLICT DO NOTHING;

DELETE FROM user_roles WHERE role IN ('ADMIN', 'OPERATOR', 'VIEWER');

ALTER TABLE user_roles
    ADD CONSTRAINT user_roles_role_check CHECK (role IN ('SUPER_ADMIN', 'VENUE_ADMIN', 'EMERGENCY_OPERATOR'));

-- Refresh tokens (RF-05). Only the SHA-256 hash is stored.
CREATE TABLE refresh_tokens (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ
);
CREATE INDEX idx_refresh_tokens_open ON refresh_tokens (user_id) WHERE revoked_at IS NULL;
