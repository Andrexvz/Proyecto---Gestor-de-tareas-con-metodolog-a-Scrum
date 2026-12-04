--liquibase formatted sql

--changeset sprint4:006-ai-user-preferences
CREATE TABLE ai_user_preferences (
    user_id BIGINT PRIMARY KEY REFERENCES users(id),
    preferences TEXT NOT NULL
);
-- Intentionally no automatic destructive rollback: preserve user preferences.
