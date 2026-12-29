CREATE TABLE auth_session (
 sid CHAR(36) PRIMARY KEY, username VARCHAR(20) NOT NULL, expires BIGINT NOT NULL, revoked BOOLEAN NOT NULL
);
CREATE INDEX session_expiry ON auth_session(expires);
CREATE TABLE refresh_token (
 digest CHAR(64) PRIMARY KEY, sid CHAR(36) NOT NULL, consumed BOOLEAN NOT NULL,
 FOREIGN KEY(sid) REFERENCES auth_session(sid) ON DELETE CASCADE
);
CREATE TABLE auth_limit (bucket VARCHAR(128) PRIMARY KEY, hits INT NOT NULL, expires BIGINT NOT NULL);
CREATE INDEX limit_expiry ON auth_limit(expires);
