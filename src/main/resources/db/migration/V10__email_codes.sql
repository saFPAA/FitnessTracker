CREATE TABLE email_codes (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(32) NOT NULL CHECK (type IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),
    code_mac BYTEA NOT NULL,
    attempts_left SMALLINT NOT NULL CHECK (attempts_left >= 0),
    expires_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, type)
);
