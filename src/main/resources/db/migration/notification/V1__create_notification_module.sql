-- Schema `notification` from docs/23-data-model.md §23.8: what was sent, to whom, over which
-- channel, and what each person wants to receive.
--
-- Three tables and no business logic. docs/12 §12.4 is absolute about it — this module never
-- decides when to send. Every row here starts as an event somebody else published, which is why
-- there is no foreign key to anything outside this schema: the account that caused a notification
-- may be gone by the time anybody reads the journal, and the journal outlives it (docs/21 §21.1).

-- No database defaults on timestamps: docs/31 decision 58. Every row is stamped from the injected
-- clock, and two sources of "now" is how a test that controls time still writes the wall clock.

CREATE TABLE notification_data.notification
(
    id              UUID                     NOT NULL,
    recipient_user_id UUID                   NOT NULL,
    type            VARCHAR(48)              NOT NULL,
    -- Everything the templates need, captured at the moment the event arrived. A message rendered
    -- from a later query would describe the world as it is now rather than as it was when the
    -- thing happened (docs/12 §12.4).
    payload         JSONB                    NOT NULL,
    -- docs/12 §12.4: {type}:{recipient}:{subject}. Built from meaning rather than from a clock, so
    -- a republished event collides with the row it already produced instead of mailing everybody
    -- twice about yesterday.
    idempotency_key VARCHAR(200)             NOT NULL,
    language        VARCHAR(35)              NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT notification_pk PRIMARY KEY (id),
    CONSTRAINT notification_idempotency_key_uk UNIQUE (idempotency_key)
);

CREATE INDEX notification_recipient_idx
    ON notification_data.notification (recipient_user_id, created_at DESC);

CREATE TABLE notification_data.notification_delivery
(
    id              UUID                     NOT NULL,
    notification_id UUID                     NOT NULL,
    channel         VARCHAR(16)              NOT NULL,
    status          VARCHAR(16)              NOT NULL,
    attempts        INTEGER                  NOT NULL DEFAULT 0,
    -- When the queue may pick this up. It carries three different waits with one column: the
    -- fifteen-minute window that batches chat notifications (docs/12 §12.5), the daily digest
    -- (§12.2), and the growing gap between failed attempts (§12.4).
    not_before      TIMESTAMP WITH TIME ZONE NOT NULL,
    last_attempt_at TIMESTAMP WITH TIME ZONE,
    sent_at         TIMESTAMP WITH TIME ZONE,
    -- Every delivery that left in the same email shares this. One email covering ten accumulated
    -- events is one email against the hourly cap of docs/12 §12.5, not ten.
    sent_batch_id   UUID,
    error           VARCHAR(1000),
    CONSTRAINT notification_delivery_pk PRIMARY KEY (id),
    CONSTRAINT notification_delivery_notification_fk FOREIGN KEY (notification_id)
        REFERENCES notification_data.notification (id) ON DELETE CASCADE,
    CONSTRAINT notification_delivery_one_per_channel_uk UNIQUE (notification_id, channel),
    CONSTRAINT notification_delivery_channel_valid CHECK (channel IN ('EMAIL', 'PUSH')),
    CONSTRAINT notification_delivery_status_valid CHECK (status IN ('QUEUED', 'SENT', 'FAILED')),
    CONSTRAINT notification_delivery_attempts_nonnegative CHECK (attempts >= 0),
    -- A sent delivery says when and in which email; anything else says neither.
    CONSTRAINT notification_delivery_sent_consistent CHECK (
        (status = 'SENT' AND sent_at IS NOT NULL AND sent_batch_id IS NOT NULL)
            OR (status <> 'SENT' AND sent_at IS NULL AND sent_batch_id IS NULL)
    )
);

-- The queue sweep of docs/21 §21.6 runs every minute and is this index: due, unsent, oldest first.
CREATE INDEX notification_delivery_due_idx
    ON notification_data.notification_delivery (status, not_before)
    WHERE status = 'QUEUED';

-- The hourly cap counts distinct emails already sent to one person, so it reads this.
CREATE INDEX notification_delivery_sent_idx
    ON notification_data.notification_delivery (sent_at)
    WHERE sent_at IS NOT NULL;

-- docs/12 §12.2: one row per type a person has an opinion about. Absence is the default, so a
-- person who never opened the settings screen has no rows here and receives everything optional.
CREATE TABLE notification_data.notification_settings
(
    user_id    UUID                     NOT NULL,
    type       VARCHAR(48)              NOT NULL,
    enabled    BOOLEAN                  NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT notification_settings_pk PRIMARY KEY (user_id, type)
);

-- The two switches docs/12 §12.2 describes as applying to the person rather than to a type: the
-- single master switch over everything optional, and the choice of a daily digest instead of
-- separate emails. Kept apart from the per-type rows because a value repeated on fourteen rows is
-- fourteen chances to disagree with itself.
CREATE TABLE notification_data.notification_preferences
(
    user_id          UUID                     NOT NULL,
    optional_enabled BOOLEAN                  NOT NULL DEFAULT TRUE,
    digest_mode      BOOLEAN                  NOT NULL DEFAULT FALSE,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT notification_preferences_pk PRIMARY KEY (user_id)
);
