--liquibase formatted sql

--changeset agile-velocity:005-revoked-jwt-tokens
CREATE TABLE revoked_jwt_tokens (
    token_id VARCHAR(36) PRIMARY KEY,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_revoked_jwt_tokens_expiry ON revoked_jwt_tokens(expires_at);
