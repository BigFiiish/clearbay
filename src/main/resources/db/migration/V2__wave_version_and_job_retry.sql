-- Wave optimistic lock + delayed job retry. Same SQL for Postgres and H2.

ALTER TABLE waves ADD COLUMN version INT NOT NULL DEFAULT 0;

ALTER TABLE jobs ADD COLUMN next_attempt_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
