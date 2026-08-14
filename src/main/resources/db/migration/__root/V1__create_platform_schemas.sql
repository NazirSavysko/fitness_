CREATE SCHEMA IF NOT EXISTS platform_data;
CREATE SCHEMA IF NOT EXISTS user_data;

CREATE TABLE platform_data.event_publication
(
    id                     UUID                     NOT NULL,
    listener_id            TEXT                     NOT NULL,
    event_type             TEXT                     NOT NULL,
    serialized_event       TEXT                     NOT NULL,
    publication_date       TIMESTAMP WITH TIME ZONE NOT NULL,
    completion_date        TIMESTAMP WITH TIME ZONE,
    status                 TEXT,
    completion_attempts    INTEGER,
    last_resubmission_date TIMESTAMP WITH TIME ZONE,
    CONSTRAINT event_publication_pk PRIMARY KEY (id)
);

CREATE INDEX event_publication_serialized_event_hash_idx
    ON platform_data.event_publication USING HASH (serialized_event);

CREATE INDEX event_publication_by_completion_date_idx
    ON platform_data.event_publication (completion_date);
