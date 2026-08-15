-- Schema `workout` from docs/23-data-model.md §23.4: the fact, as opposed to the intent that
-- `plan` holds. It repeats the shape of a programme but stores a COPY, never a reference
-- (docs/31 items 17 and 18), which is why `exercise_name` and `measurement_type` are duplicated
-- here and why there is no foreign key into `plan_data` or `exercise_data`: renaming, hiding or
-- deleting anything over there must leave a recorded session byte for byte as it was.
--
-- Weight and repetitions live only on the step (docs/31 item 19). There is deliberately no weight
-- column on `workout_set`.
--
-- The metric columns of the next task — estimated_1rm, fatigue_pct, fatigue_last_pct,
-- fatigue_avg_pct, fatigue_index — exist and stay null. Adding columns to a table that grows this
-- fast is worse than leaving them empty for one task.

CREATE TABLE workout_data.workout_session
(
    id               UUID                     NOT NULL,
    user_id          UUID                     NOT NULL,
    plan_id          UUID,
    plan_day_id      UUID,
    day_name         VARCHAR(100)             NOT NULL,
    status           VARCHAR(16)              NOT NULL,
    started_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at      TIMESTAMP WITH TIME ZONE,
    user_timezone    VARCHAR(64)              NOT NULL,
    -- Derived from started_at in user_timezone at ingestion: a session started at 23:50 belongs to
    -- that day, not the next one (docs/07 §7.2). Stored because history is read by date.
    workout_date     DATE                     NOT NULL,
    note             VARCHAR(2000),
    total_tonnage_kg NUMERIC(10, 2),
    total_reps       INTEGER,
    total_sets       INTEGER,
    fatigue_index    NUMERIC(5, 2),
    duration_sec     INTEGER,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version          BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT workout_session_pk PRIMARY KEY (id),
    CONSTRAINT workout_session_status_valid CHECK (
        status IN ('IN_PROGRESS', 'COMPLETED', 'ABANDONED', 'CANCELLED')
    ),
    CONSTRAINT workout_session_day_name_valid CHECK (char_length(btrim(day_name)) BETWEEN 1 AND 100),
    CONSTRAINT workout_session_timezone_not_blank CHECK (btrim(user_timezone) <> ''),
    CONSTRAINT workout_session_finish_ordered CHECK (finished_at IS NULL OR finished_at >= started_at),
    -- docs/14 §14.4: only a session that is over carries an end time.
    CONSTRAINT workout_session_finish_consistent CHECK (
        (status = 'IN_PROGRESS' AND finished_at IS NULL)
        OR (status <> 'IN_PROGRESS' AND finished_at IS NOT NULL)
    ),
    CONSTRAINT workout_session_tonnage_nonnegative CHECK (
        total_tonnage_kg IS NULL OR total_tonnage_kg >= 0
    ),
    CONSTRAINT workout_session_reps_nonnegative CHECK (total_reps IS NULL OR total_reps >= 0),
    CONSTRAINT workout_session_sets_nonnegative CHECK (total_sets IS NULL OR total_sets >= 0),
    CONSTRAINT workout_session_duration_nonnegative CHECK (duration_sec IS NULL OR duration_sec >= 0),
    CONSTRAINT workout_session_timestamps_ordered CHECK (updated_at >= created_at),
    CONSTRAINT workout_session_version_nonnegative CHECK (version >= 0)
);

-- docs/23 §23.10: the history list and the weekly summary.
CREATE INDEX workout_session_history_idx
    ON workout_data.workout_session (user_id, started_at DESC);
-- docs/07 §7.2: at most one session may be running, and finding it must be instant.
CREATE UNIQUE INDEX workout_session_in_progress_idx
    ON workout_data.workout_session (user_id)
    WHERE status = 'IN_PROGRESS';
CREATE INDEX workout_session_date_idx
    ON workout_data.workout_session (user_id, workout_date DESC);
CREATE INDEX workout_session_plan_day_idx
    ON workout_data.workout_session (plan_day_id)
    WHERE plan_day_id IS NOT NULL;
CREATE INDEX workout_session_plan_idx
    ON workout_data.workout_session (plan_id)
    WHERE plan_id IS NOT NULL;

CREATE TABLE workout_data.workout_block
(
    id                   UUID        NOT NULL,
    session_id           UUID        NOT NULL,
    type                 VARCHAR(16) NOT NULL,
    order_index          INTEGER     NOT NULL,
    planned_rounds       INTEGER     NOT NULL,
    completed_rounds     INTEGER     NOT NULL DEFAULT 0,
    rest_after_round_sec INTEGER     NOT NULL DEFAULT 0,
    CONSTRAINT workout_block_pk PRIMARY KEY (id),
    CONSTRAINT workout_block_session_fk FOREIGN KEY (session_id)
        REFERENCES workout_data.workout_session (id) ON DELETE CASCADE,
    CONSTRAINT workout_block_type_valid CHECK (
        type IN ('SINGLE', 'SUPERSET', 'TRISET', 'GIANT_SET', 'CIRCUIT')
    ),
    CONSTRAINT workout_block_order_nonnegative CHECK (order_index >= 0),
    CONSTRAINT workout_block_planned_rounds_range CHECK (planned_rounds BETWEEN 1 AND 20),
    CONSTRAINT workout_block_completed_rounds_range CHECK (completed_rounds BETWEEN 0 AND 20),
    CONSTRAINT workout_block_rest_range CHECK (rest_after_round_sec BETWEEN 0 AND 600),
    CONSTRAINT workout_block_order_uk UNIQUE (session_id, order_index) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX workout_block_session_idx ON workout_data.workout_block (session_id, order_index);

CREATE TABLE workout_data.workout_exercise
(
    id               UUID         NOT NULL,
    workout_block_id UUID         NOT NULL,
    -- Catalogue reference by identifier only, with no foreign key: the name and the measurement
    -- type beside it are copies taken at the time of the session (docs/23 §23.4).
    exercise_id      UUID         NOT NULL,
    exercise_name    VARCHAR(120) NOT NULL,
    measurement_type VARCHAR(20)  NOT NULL,
    order_index      INTEGER      NOT NULL,
    note             VARCHAR(1000),
    skipped          BOOLEAN      NOT NULL DEFAULT FALSE,
    tonnage_kg       NUMERIC(10, 2),
    reps             INTEGER,
    working_sets     INTEGER,
    fatigue_last_pct NUMERIC(5, 2),
    fatigue_avg_pct  NUMERIC(5, 2),
    CONSTRAINT workout_exercise_pk PRIMARY KEY (id),
    CONSTRAINT workout_exercise_block_fk FOREIGN KEY (workout_block_id)
        REFERENCES workout_data.workout_block (id) ON DELETE CASCADE,
    CONSTRAINT workout_exercise_measurement_valid CHECK (
        measurement_type IN ('WEIGHT_REPS', 'REPS_ONLY', 'TIME', 'DISTANCE_TIME')
    ),
    CONSTRAINT workout_exercise_name_valid CHECK (char_length(btrim(exercise_name)) BETWEEN 1 AND 120),
    CONSTRAINT workout_exercise_order_nonnegative CHECK (order_index >= 0),
    CONSTRAINT workout_exercise_tonnage_nonnegative CHECK (tonnage_kg IS NULL OR tonnage_kg >= 0),
    CONSTRAINT workout_exercise_reps_nonnegative CHECK (reps IS NULL OR reps >= 0),
    CONSTRAINT workout_exercise_sets_nonnegative CHECK (working_sets IS NULL OR working_sets >= 0),
    CONSTRAINT workout_exercise_order_uk UNIQUE (workout_block_id, order_index)
        DEFERRABLE INITIALLY DEFERRED
);

-- docs/23 §23.10: the progress chart for one exercise.
CREATE INDEX workout_exercise_progress_idx
    ON workout_data.workout_exercise (exercise_id, workout_block_id);
CREATE INDEX workout_exercise_block_idx
    ON workout_data.workout_exercise (workout_block_id, order_index);

CREATE TABLE workout_data.workout_set
(
    id                  UUID        NOT NULL,
    workout_exercise_id UUID        NOT NULL,
    set_number          INTEGER     NOT NULL,
    -- Which round of the block this set belongs to. For a single block it equals set_number
    -- (docs/06 §6.6).
    round_number        INTEGER     NOT NULL DEFAULT 1,
    purpose             VARCHAR(16) NOT NULL,
    technique           VARCHAR(16) NOT NULL,
    to_failure          BOOLEAN     NOT NULL DEFAULT FALSE,
    forced_reps         BOOLEAN     NOT NULL DEFAULT FALSE,
    cheating            BOOLEAN     NOT NULL DEFAULT FALSE,
    rpe                 NUMERIC(3, 1),
    completed_at        TIMESTAMP WITH TIME ZONE,
    rest_taken_sec      INTEGER,
    planned_weight_kg   NUMERIC(6, 2),
    planned_reps        INTEGER,
    tonnage_kg          NUMERIC(10, 2),
    total_reps          INTEGER,
    estimated_1rm       NUMERIC(6, 1),
    fatigue_pct         NUMERIC(5, 2),
    CONSTRAINT workout_set_pk PRIMARY KEY (id),
    CONSTRAINT workout_set_exercise_fk FOREIGN KEY (workout_exercise_id)
        REFERENCES workout_data.workout_exercise (id) ON DELETE CASCADE,
    CONSTRAINT workout_set_number_range CHECK (set_number BETWEEN 1 AND 50),
    CONSTRAINT workout_set_round_range CHECK (round_number BETWEEN 1 AND 20),
    CONSTRAINT workout_set_purpose_valid CHECK (purpose IN ('WARMUP', 'WORKING')),
    CONSTRAINT workout_set_technique_valid CHECK (technique IN ('NORMAL', 'DROPSET', 'REST_PAUSE')),
    CONSTRAINT workout_set_rpe_range CHECK (rpe IS NULL OR rpe BETWEEN 1 AND 10),
    CONSTRAINT workout_set_rest_range CHECK (rest_taken_sec IS NULL OR rest_taken_sec BETWEEN 0 AND 7200),
    CONSTRAINT workout_set_planned_weight_range CHECK (
        planned_weight_kg IS NULL OR planned_weight_kg BETWEEN 0 AND 500
    ),
    CONSTRAINT workout_set_planned_reps_range CHECK (planned_reps IS NULL OR planned_reps BETWEEN 1 AND 200),
    CONSTRAINT workout_set_tonnage_nonnegative CHECK (tonnage_kg IS NULL OR tonnage_kg >= 0),
    CONSTRAINT workout_set_reps_nonnegative CHECK (total_reps IS NULL OR total_reps >= 0),
    CONSTRAINT workout_set_number_uk UNIQUE (workout_exercise_id, set_number)
        DEFERRABLE INITIALLY DEFERRED
);

-- docs/23 §23.10: sets are always read in order.
CREATE INDEX workout_set_order_idx ON workout_data.workout_set (workout_exercise_id, set_number);

CREATE TABLE workout_data.workout_set_step
(
    id            UUID    NOT NULL,
    workout_set_id UUID   NOT NULL,
    step_number   INTEGER NOT NULL,
    weight_kg     NUMERIC(6, 2),
    reps          INTEGER,
    duration_sec  INTEGER,
    distance_m    NUMERIC(8, 2),
    CONSTRAINT workout_set_step_pk PRIMARY KEY (id),
    CONSTRAINT workout_set_step_set_fk FOREIGN KEY (workout_set_id)
        REFERENCES workout_data.workout_set (id) ON DELETE CASCADE,
    -- docs/06 §6.8: at most five steps in one set; an ordinary set has exactly one.
    CONSTRAINT workout_set_step_number_range CHECK (step_number BETWEEN 1 AND 5),
    CONSTRAINT workout_set_step_weight_range CHECK (weight_kg IS NULL OR weight_kg BETWEEN 0 AND 500),
    CONSTRAINT workout_set_step_reps_range CHECK (reps IS NULL OR reps BETWEEN 1 AND 200),
    CONSTRAINT workout_set_step_duration_range CHECK (
        duration_sec IS NULL OR duration_sec BETWEEN 1 AND 86400
    ),
    CONSTRAINT workout_set_step_distance_range CHECK (
        distance_m IS NULL OR distance_m BETWEEN 0 AND 100000
    ),
    CONSTRAINT workout_set_step_number_uk UNIQUE (workout_set_id, step_number)
        DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX workout_set_step_set_idx ON workout_data.workout_set_step (workout_set_id, step_number);

-- docs/11 §11.2: a video is never a standalone object, only an attachment to one recorded set.
-- The file itself lives in `media`; only its identifier is kept here.
CREATE TABLE workout_data.workout_video
(
    id             UUID                     NOT NULL,
    workout_set_id UUID                     NOT NULL,
    media_file_id  UUID                     NOT NULL,
    requested_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    uploaded_at    TIMESTAMP WITH TIME ZONE,
    CONSTRAINT workout_video_pk PRIMARY KEY (id),
    CONSTRAINT workout_video_set_fk FOREIGN KEY (workout_set_id)
        REFERENCES workout_data.workout_set (id) ON DELETE CASCADE,
    CONSTRAINT workout_video_media_uk UNIQUE (media_file_id),
    CONSTRAINT workout_video_upload_ordered CHECK (uploaded_at IS NULL OR uploaded_at >= requested_at)
);

CREATE INDEX workout_video_set_idx ON workout_data.workout_video (workout_set_id);

-- Created now and written by the metrics task (prompt 46). Present from the start because adding a
-- table with a unique index to a live history is more disruptive than shipping it empty.
CREATE TABLE workout_data.personal_record
(
    id             UUID                     NOT NULL,
    user_id        UUID                     NOT NULL,
    exercise_id    UUID                     NOT NULL,
    record_type    VARCHAR(32)              NOT NULL,
    value          NUMERIC(10, 2)           NOT NULL,
    workout_set_id UUID,
    achieved_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT personal_record_pk PRIMARY KEY (id),
    CONSTRAINT personal_record_set_fk FOREIGN KEY (workout_set_id)
        REFERENCES workout_data.workout_set (id) ON DELETE SET NULL,
    CONSTRAINT personal_record_type_valid CHECK (
        record_type IN ('MAX_WEIGHT', 'MAX_REPS', 'MAX_SET_TONNAGE',
                        'MAX_ESTIMATED_1RM', 'MAX_EXERCISE_TONNAGE')
    )
);

-- docs/23 §23.10: one record of each type per exercise per person.
CREATE UNIQUE INDEX personal_record_unique_idx
    ON workout_data.personal_record (user_id, exercise_id, record_type);
