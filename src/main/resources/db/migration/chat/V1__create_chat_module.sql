-- Schema `chat` from docs/23-data-model.md §23.6: private messaging between a client and their
-- trainer, and the trainer's comments on sessions and videos.
--
-- Nothing here is ever deleted by the application. A deleted message becomes a tombstone, a
-- conversation outlives the collaboration that created it, and a comment outlives both. What
-- disappears is access, and access is not stored here — it is asked of `coaching` on every request.

-- No database defaults on timestamps: docs/31 decision 58. Every entity here stamps its own from
-- the injected clock, and two sources of "now" is how a test that controls time still writes the
-- wall clock.

CREATE TABLE chat_data.conversation
(
    id                 UUID                     NOT NULL,
    trainer_user_id    UUID                     NOT NULL,
    client_user_id     UUID                     NOT NULL,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    last_message_at    TIMESTAMP WITH TIME ZONE,
    -- docs/21 §21.1: an account can be deleted, and the other side is owed an explanation for the
    -- wall of tombstones rather than a conversation that appears to have talked to itself.
    trainer_deleted_at TIMESTAMP WITH TIME ZONE,
    client_deleted_at  TIMESTAMP WITH TIME ZONE,
    version            BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT conversation_pk PRIMARY KEY (id),
    CONSTRAINT conversation_distinct_parties CHECK (trainer_user_id <> client_user_id),
    CONSTRAINT conversation_version_nonnegative CHECK (version >= 0)
);

-- docs/10 §10.2: one conversation per pair, and a repeat collaboration continues the same one.
-- The uniqueness is on the pair rather than on the relationship precisely because the conversation
-- outlives the relationship.
CREATE UNIQUE INDEX conversation_pair_uk
    ON chat_data.conversation (trainer_user_id, client_user_id);
-- Both halves of the unread query start from one of these.
CREATE INDEX conversation_client_idx ON chat_data.conversation (client_user_id);
CREATE INDEX conversation_trainer_idx ON chat_data.conversation (trainer_user_id);

CREATE TABLE chat_data.message
(
    id                  UUID                     NOT NULL,
    conversation_id     UUID                     NOT NULL,
    sender_user_id      UUID                     NOT NULL,
    body                VARCHAR(4000),
    reply_to_message_id UUID,
    ref_type            VARCHAR(16)              NOT NULL DEFAULT 'NONE',
    ref_id              UUID,
    is_deleted          BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT message_pk PRIMARY KEY (id),
    CONSTRAINT message_conversation_fk FOREIGN KEY (conversation_id)
        REFERENCES chat_data.conversation (id) ON DELETE CASCADE,
    CONSTRAINT message_reply_fk FOREIGN KEY (reply_to_message_id)
        REFERENCES chat_data.message (id) ON DELETE SET NULL,
    CONSTRAINT message_ref_type_valid CHECK (ref_type IN ('NONE', 'WORKOUT', 'EXERCISE')),
    -- A reference is a type and a target together, or neither. The same rule the aggregate enforces,
    -- written where it cannot be bypassed by a future code path.
    CONSTRAINT message_ref_consistent CHECK (
        (ref_type = 'NONE' AND ref_id IS NULL) OR (ref_type <> 'NONE' AND ref_id IS NOT NULL)
    ),
    -- A live message has something in it; a tombstone has nothing left (docs/10 §10.2).
    CONSTRAINT message_body_matches_state CHECK (
        (is_deleted = FALSE AND body IS NOT NULL) OR (is_deleted = TRUE AND body IS NULL)
    )
);

-- THE index of this module. Both the message cursor and the unread count are range scans over
-- (conversation_id, created_at, id) — the same total order in both places, which is what stops a
-- page from skipping a message that shares a microsecond with the one before it.
CREATE INDEX message_conversation_order_idx
    ON chat_data.message (conversation_id, created_at, id);
-- Account deletion walks one person's messages and nothing else.
CREATE INDEX message_sender_idx ON chat_data.message (sender_user_id) WHERE is_deleted = FALSE;

CREATE TABLE chat_data.message_attachment
(
    id            UUID    NOT NULL,
    message_id    UUID    NOT NULL,
    media_file_id UUID    NOT NULL,
    position      INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT message_attachment_pk PRIMARY KEY (id),
    CONSTRAINT message_attachment_message_fk FOREIGN KEY (message_id)
        REFERENCES chat_data.message (id) ON DELETE CASCADE,
    -- docs/11 §11.4: only the identifier, never a path or a link.
    CONSTRAINT message_attachment_file_uk UNIQUE (media_file_id),
    CONSTRAINT message_attachment_position_valid CHECK (position >= 0 AND position < 5)
);

CREATE INDEX message_attachment_message_idx
    ON chat_data.message_attachment (message_id, position);

CREATE TABLE chat_data.message_read
(
    id                   UUID                     NOT NULL,
    conversation_id      UUID                     NOT NULL,
    user_id              UUID                     NOT NULL,
    last_read_message_id UUID                     NOT NULL,
    -- Denormalised from the message it points at. Without it the unread count has to join back to
    -- the message table to learn where the pointer sits, on the endpoint every client polls every
    -- sixty seconds. It is written once per read and never changes meaning, because a message's
    -- own timestamp never changes.
    last_read_created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    read_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT message_read_pk PRIMARY KEY (id),
    CONSTRAINT message_read_conversation_fk FOREIGN KEY (conversation_id)
        REFERENCES chat_data.conversation (id) ON DELETE CASCADE,
    CONSTRAINT message_read_message_fk FOREIGN KEY (last_read_message_id)
        REFERENCES chat_data.message (id) ON DELETE CASCADE,
    -- One pointer per participant per conversation, enforced here rather than hoped for: two
    -- devices marking the same conversation read at the same moment both find nothing and both
    -- insert.
    CONSTRAINT message_read_participant_uk UNIQUE (conversation_id, user_id)
);

CREATE TABLE chat_data.workout_comment
(
    id                 UUID                     NOT NULL,
    workout_session_id UUID                     NOT NULL,
    client_user_id     UUID                     NOT NULL,
    trainer_user_id    UUID                     NOT NULL,
    body               VARCHAR(2000),
    is_deleted         BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT workout_comment_pk PRIMARY KEY (id),
    CONSTRAINT workout_comment_distinct_parties CHECK (client_user_id <> trainer_user_id),
    CONSTRAINT workout_comment_body_matches_state CHECK (
        (is_deleted = FALSE AND body IS NOT NULL) OR (is_deleted = TRUE AND body IS NULL)
    )
);

-- There is no foreign key to workout_data.workout_session on purpose. docs/20 §20.3 rule 4: a
-- reference between modules is an identifier, not a join — a constraint here would make the two
-- schemas one schema wearing two names.
CREATE INDEX workout_comment_session_idx
    ON chat_data.workout_comment (workout_session_id, created_at);
-- The bulk counts endpoint reads exactly this.
CREATE INDEX workout_comment_counts_idx
    ON chat_data.workout_comment (workout_session_id)
    WHERE is_deleted = FALSE;
CREATE INDEX workout_comment_trainer_idx
    ON chat_data.workout_comment (trainer_user_id)
    WHERE is_deleted = FALSE;

CREATE TABLE chat_data.video_comment
(
    id               UUID                     NOT NULL,
    workout_video_id UUID                     NOT NULL,
    client_user_id   UUID                     NOT NULL,
    trainer_user_id  UUID                     NOT NULL,
    body             VARCHAR(2000),
    is_deleted       BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT video_comment_pk PRIMARY KEY (id),
    CONSTRAINT video_comment_distinct_parties CHECK (client_user_id <> trainer_user_id),
    CONSTRAINT video_comment_body_matches_state CHECK (
        (is_deleted = FALSE AND body IS NOT NULL) OR (is_deleted = TRUE AND body IS NULL)
    )
);

CREATE INDEX video_comment_video_idx
    ON chat_data.video_comment (workout_video_id, created_at);
CREATE INDEX video_comment_trainer_idx
    ON chat_data.video_comment (trainer_user_id)
    WHERE is_deleted = FALSE;
