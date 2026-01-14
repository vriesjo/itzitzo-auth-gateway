CREATE TABLE IF NOT EXISTS sessions
(
    id                SERIAL PRIMARY KEY,
    sessionKey      VARCHAR(250)  NOT NULL UNIQUE,
    sessionValue      VARCHAR(250)  NOT NULL UNIQUE,
    expiresAt         TIMESTAMP NOT NULL
    );
