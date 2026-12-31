ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;
CREATE TABLE account_action (
 event_id CHAR(36) PRIMARY KEY, user_id BIGINT NOT NULL, purpose VARCHAR(10) NOT NULL,
 digest CHAR(64) UNIQUE, expires BIGINT NOT NULL, state VARCHAR(16) NOT NULL,
 due BIGINT NOT NULL, FOREIGN KEY(user_id) REFERENCES users(user_id)
);
CREATE INDEX action_jobs ON account_action(state,due);
CREATE INDEX action_user ON account_action(user_id,purpose,expires);
