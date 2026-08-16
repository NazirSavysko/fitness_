-- Schema `coaching` from docs/23-data-model.md §23.5: the relationship between a trainer and a
-- client, and the single question every module above level 3 asks about it.
--
-- The row is never deleted. A declined, cancelled, expired or ended relationship is history and
-- stays (docs/09 §9.3); a new collaboration is a new row, never a resurrection of an old one.

CREATE TABLE coaching_data.coaching_relation
(
    id              UUID                     NOT NULL,
    trainer_user_id UUID                     NOT NULL,
    client_user_id  UUID                     NOT NULL,
    status          VARCHAR(20)              NOT NULL,
    requested_by    VARCHAR(8)               NOT NULL,
    request_message VARCHAR(1000),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at      TIMESTAMP WITH TIME ZONE,
    ended_at        TIMESTAMP WITH TIME ZONE,
    ended_by        UUID,
    end_reason      VARCHAR(1000),
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version         BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT coaching_relation_pk PRIMARY KEY (id),
    CONSTRAINT coaching_relation_status_valid CHECK (
        status IN ('PENDING_TRAINER', 'PENDING_CLIENT', 'ACTIVE', 'SUSPENDED',
                   'DECLINED', 'CANCELLED', 'EXPIRED', 'ENDED')
    ),
    CONSTRAINT coaching_relation_requested_by_valid CHECK (requested_by IN ('TRAINER', 'CLIENT')),
    -- docs/31 item 12: a trainer does not coach themselves.
    CONSTRAINT coaching_relation_distinct_parties CHECK (trainer_user_id <> client_user_id),
    -- docs/14 §14.2: a relationship that has ever been live carries the moment it started, and one
    -- that is over carries the moment it ended.
    CONSTRAINT coaching_relation_started_when_live CHECK (
        status NOT IN ('ACTIVE', 'SUSPENDED', 'ENDED') OR started_at IS NOT NULL
    ),
    CONSTRAINT coaching_relation_ended_when_terminal CHECK (
        status NOT IN ('DECLINED', 'CANCELLED', 'EXPIRED', 'ENDED') OR ended_at IS NOT NULL
    ),
    CONSTRAINT coaching_relation_timestamps_ordered CHECK (
        (started_at IS NULL OR started_at >= created_at)
        AND (ended_at IS NULL OR ended_at >= created_at)
        AND updated_at >= created_at
    ),
    CONSTRAINT coaching_relation_version_nonnegative CHECK (version >= 0)
);

-- docs/31 item 12, and the reason this is an index rather than an application check: two accepts
-- arriving at the same instant both read "no active relation" and both insert. Only the database
-- can refuse the second one.
CREATE UNIQUE INDEX coaching_relation_one_active_client_idx
    ON coaching_data.coaching_relation (client_user_id)
    WHERE status IN ('ACTIVE', 'SUSPENDED');

-- docs/09 §9.3: no second request to the same trainer while one is still waiting for an answer.
CREATE UNIQUE INDEX coaching_relation_one_pending_pair_idx
    ON coaching_data.coaching_relation (trainer_user_id, client_user_id)
    WHERE status IN ('PENDING_TRAINER', 'PENDING_CLIENT');

-- The access check is asked on nearly every request above level 3; it must never scan.
CREATE INDEX coaching_relation_access_idx
    ON coaching_data.coaching_relation (client_user_id, trainer_user_id, status);
CREATE INDEX coaching_relation_trainer_idx
    ON coaching_data.coaching_relation (trainer_user_id, status, created_at DESC);
CREATE INDEX coaching_relation_client_idx
    ON coaching_data.coaching_relation (client_user_id, status, created_at DESC);
-- The daily expiry job reads exactly this.
CREATE INDEX coaching_relation_pending_age_idx
    ON coaching_data.coaching_relation (created_at)
    WHERE status IN ('PENDING_TRAINER', 'PENDING_CLIENT');
