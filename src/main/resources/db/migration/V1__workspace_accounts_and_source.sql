-- Preserve the names and allocation sizes used by the original Hibernate schema.
CREATE SEQUENCE IF NOT EXISTS devintel_account_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE IF NOT EXISTS source_unit_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE IF NOT EXISTS devintel_account (
    id BIGINT PRIMARY KEY,
    username VARCHAR(40) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL
);

CREATE TABLE IF NOT EXISTS source_unit (
    id BIGINT PRIMARY KEY,
    symbol TEXT,
    path TEXT,
    first_line INTEGER NOT NULL,
    last_line INTEGER NOT NULL,
    body TEXT,
    facts TEXT,
    links TEXT,
    embedding TEXT
);

-- Unassigned legacy rows remain private. Never grant them to the first account to register.
ALTER TABLE source_unit ADD COLUMN IF NOT EXISTS owner VARCHAR(40);
CREATE INDEX IF NOT EXISTS source_owner_revision ON source_unit (owner, id);
