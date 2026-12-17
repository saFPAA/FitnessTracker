ALTER TABLE users
    ADD COLUMN is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN demo_expires_at TIMESTAMPTZ,
    ADD CONSTRAINT chk_users_demo_expiry
        CHECK (is_demo = (demo_expires_at IS NOT NULL));

CREATE INDEX idx_users_demo_expiry
    ON users (demo_expires_at)
    WHERE is_demo;