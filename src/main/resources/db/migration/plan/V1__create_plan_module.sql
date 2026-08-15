-- Schema `plan` from docs/23-data-model.md §23.3: programme -> day -> block -> exercise ->
-- planned set -> planned step. The BLOCK level exists for every exercise, including a plain
-- single one (docs/06 §6.2, docs/31 item 26).
--
-- Three deliberate refinements over §23.3, which states that field names are working names:
--   * `plan_set.set_number` and `plan_set_step.step_number` are called `order_index` here so that
--     all five levels share one ordering concept and one invariant: contiguous from zero.
--   * every ordering uniqueness constraint is DEFERRABLE INITIALLY DEFERRED. Reordering rewrites
--     the whole sibling list, and Postgres would otherwise reject the intermediate states of a
--     legitimate permutation.
--   * `target_reps_min` / `target_reps_max` are nullable: docs/05 §5.10 gives repetitions only to
--     WEIGHT_REPS and REPS_ONLY exercises, and a time or distance exercise has none.
--
-- Weight and repetitions live only on the step (docs/31 item 19); there is no such column on
-- `plan_set`, and an ordinary set is a set with a single step.

CREATE TABLE plan_data.training_plan
(
    id             UUID                     NOT NULL,
    owner_user_id  UUID                     NOT NULL,
    author_user_id UUID                     NOT NULL,
    name           VARCHAR(100)             NOT NULL,
    description    VARCHAR(1000),
    goal           VARCHAR(20),
    level          VARCHAR(20),
    duration_weeks INTEGER,
    kind           VARCHAR(16)              NOT NULL,
    status         VARCHAR(16)              NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version        BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT training_plan_pk PRIMARY KEY (id),
    CONSTRAINT training_plan_name_valid CHECK (char_length(btrim(name)) BETWEEN 1 AND 100),
    CONSTRAINT training_plan_description_length CHECK (
        description IS NULL OR char_length(description) <= 1000
    ),
    CONSTRAINT training_plan_goal_valid CHECK (
        goal IS NULL OR goal IN ('MUSCLE', 'WEIGHT_LOSS', 'STRENGTH', 'ENDURANCE', 'MAINTENANCE')
    ),
    CONSTRAINT training_plan_level_valid CHECK (
        level IS NULL OR level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')
    ),
    CONSTRAINT training_plan_duration_range CHECK (
        duration_weeks IS NULL OR duration_weeks BETWEEN 1 AND 52
    ),
    CONSTRAINT training_plan_kind_valid CHECK (kind IN ('PERSONAL', 'TEMPLATE')),
    CONSTRAINT training_plan_status_valid CHECK (
        status IN ('DRAFT', 'ACTIVE', 'INACTIVE', 'ARCHIVED')
    ),
    -- docs/14 §14.3: a trainer's template has no activity states, it either exists or is archived.
    CONSTRAINT training_plan_template_never_active CHECK (
        kind = 'PERSONAL' OR status IN ('DRAFT', 'ARCHIVED')
    ),
    CONSTRAINT training_plan_timestamps_ordered CHECK (updated_at >= created_at),
    CONSTRAINT training_plan_version_nonnegative CHECK (version >= 0)
);

-- docs/05 §5.3: exactly one active programme per person.
CREATE UNIQUE INDEX training_plan_one_active_idx
    ON plan_data.training_plan (owner_user_id)
    WHERE status = 'ACTIVE';
CREATE INDEX training_plan_owner_idx
    ON plan_data.training_plan (owner_user_id, status, updated_at DESC, id DESC);
CREATE INDEX training_plan_author_template_idx
    ON plan_data.training_plan (author_user_id, kind, updated_at DESC, id DESC);

CREATE TABLE plan_data.plan_day
(
    id          UUID         NOT NULL,
    plan_id     UUID         NOT NULL,
    name        VARCHAR(100) NOT NULL,
    order_index INTEGER      NOT NULL,
    note        VARCHAR(1000),
    CONSTRAINT plan_day_pk PRIMARY KEY (id),
    CONSTRAINT plan_day_plan_fk FOREIGN KEY (plan_id)
        REFERENCES plan_data.training_plan (id) ON DELETE CASCADE,
    CONSTRAINT plan_day_name_valid CHECK (char_length(btrim(name)) BETWEEN 1 AND 100),
    CONSTRAINT plan_day_order_nonnegative CHECK (order_index >= 0),
    CONSTRAINT plan_day_note_length CHECK (note IS NULL OR char_length(note) <= 1000),
    CONSTRAINT plan_day_order_uk UNIQUE (plan_id, order_index) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX plan_day_plan_idx ON plan_data.plan_day (plan_id, order_index);

CREATE TABLE plan_data.plan_block
(
    id                    UUID        NOT NULL,
    plan_day_id           UUID        NOT NULL,
    type                  VARCHAR(16) NOT NULL,
    order_index           INTEGER     NOT NULL,
    rounds                INTEGER     NOT NULL,
    rest_after_round_sec  INTEGER     NOT NULL,
    rest_inside_round_sec INTEGER     NOT NULL DEFAULT 0,
    note                  VARCHAR(1000),
    CONSTRAINT plan_block_pk PRIMARY KEY (id),
    CONSTRAINT plan_block_day_fk FOREIGN KEY (plan_day_id)
        REFERENCES plan_data.plan_day (id) ON DELETE CASCADE,
    CONSTRAINT plan_block_type_valid CHECK (
        type IN ('SINGLE', 'SUPERSET', 'TRISET', 'GIANT_SET', 'CIRCUIT')
    ),
    CONSTRAINT plan_block_order_nonnegative CHECK (order_index >= 0),
    -- docs/06 §6.8: 1-20 rounds, rest 0-600 seconds.
    CONSTRAINT plan_block_rounds_range CHECK (rounds BETWEEN 1 AND 20),
    CONSTRAINT plan_block_rest_after_range CHECK (rest_after_round_sec BETWEEN 0 AND 600),
    CONSTRAINT plan_block_rest_inside_range CHECK (rest_inside_round_sec BETWEEN 0 AND 600),
    -- docs/06 §6.3: inside a superset the rest is zero by definition; a circuit sets it.
    CONSTRAINT plan_block_rest_inside_consistent CHECK (
        type = 'CIRCUIT' OR rest_inside_round_sec = 0
    ),
    CONSTRAINT plan_block_note_length CHECK (note IS NULL OR char_length(note) <= 1000),
    CONSTRAINT plan_block_order_uk UNIQUE (plan_day_id, order_index) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX plan_block_day_idx ON plan_data.plan_block (plan_day_id, order_index);

CREATE TABLE plan_data.plan_block_exercise
(
    id                  UUID        NOT NULL,
    plan_block_id       UUID        NOT NULL,
    exercise_id         UUID        NOT NULL,
    order_index         INTEGER     NOT NULL,
    target_reps_min     INTEGER,
    target_reps_max     INTEGER,
    target_weight_kg    NUMERIC(6, 2),
    target_percent_1rm  NUMERIC(5, 2),
    target_duration_sec INTEGER,
    target_distance_m   NUMERIC(8, 2),
    tempo               VARCHAR(7),
    rest_sec            INTEGER,
    last_set_to_failure BOOLEAN     NOT NULL DEFAULT FALSE,
    planned_technique   VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
    note                VARCHAR(1000),
    detailed_mode       BOOLEAN     NOT NULL DEFAULT FALSE,
    CONSTRAINT plan_block_exercise_pk PRIMARY KEY (id),
    CONSTRAINT plan_block_exercise_block_fk FOREIGN KEY (plan_block_id)
        REFERENCES plan_data.plan_block (id) ON DELETE CASCADE,
    CONSTRAINT plan_block_exercise_catalogue_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id),
    -- docs/05 §5.5: the same exercise may not appear twice inside one block. Deferred because a
    -- merge moves exercises between blocks inside a single transaction.
    CONSTRAINT plan_block_exercise_unique_uk UNIQUE (plan_block_id, exercise_id)
        DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT plan_block_exercise_order_uk UNIQUE (plan_block_id, order_index)
        DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT plan_block_exercise_order_nonnegative CHECK (order_index >= 0),
    CONSTRAINT plan_block_exercise_reps_range CHECK (
        (target_reps_min IS NULL AND target_reps_max IS NULL)
        OR (target_reps_min BETWEEN 1 AND 200
            AND target_reps_max BETWEEN 1 AND 200
            AND target_reps_min <= target_reps_max)
    ),
    CONSTRAINT plan_block_exercise_weight_range CHECK (
        target_weight_kg IS NULL OR target_weight_kg BETWEEN 0 AND 500
    ),
    CONSTRAINT plan_block_exercise_percent_range CHECK (
        target_percent_1rm IS NULL OR target_percent_1rm BETWEEN 1 AND 200
    ),
    CONSTRAINT plan_block_exercise_duration_range CHECK (
        target_duration_sec IS NULL OR target_duration_sec BETWEEN 1 AND 86400
    ),
    CONSTRAINT plan_block_exercise_distance_range CHECK (
        target_distance_m IS NULL OR target_distance_m BETWEEN 0 AND 100000
    ),
    CONSTRAINT plan_block_exercise_tempo_format CHECK (
        tempo IS NULL OR tempo ~ '^[0-9]-[0-9]-[0-9]-[0-9]$'
    ),
    CONSTRAINT plan_block_exercise_rest_range CHECK (rest_sec IS NULL OR rest_sec BETWEEN 0 AND 600),
    CONSTRAINT plan_block_exercise_technique_valid CHECK (
        planned_technique IN ('NORMAL', 'DROPSET', 'REST_PAUSE')
    ),
    CONSTRAINT plan_block_exercise_note_length CHECK (note IS NULL OR char_length(note) <= 1000)
);

CREATE INDEX plan_block_exercise_block_idx
    ON plan_data.plan_block_exercise (plan_block_id, order_index);
CREATE INDEX plan_block_exercise_catalogue_idx
    ON plan_data.plan_block_exercise (exercise_id, plan_block_id);

CREATE TABLE plan_data.plan_exercise_alternative
(
    plan_block_exercise_id UUID    NOT NULL,
    exercise_id            UUID    NOT NULL,
    order_index            INTEGER NOT NULL,
    CONSTRAINT plan_exercise_alternative_pk PRIMARY KEY (plan_block_exercise_id, order_index),
    CONSTRAINT plan_exercise_alternative_unique_uk UNIQUE (plan_block_exercise_id, exercise_id)
        DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT plan_exercise_alternative_owner_fk FOREIGN KEY (plan_block_exercise_id)
        REFERENCES plan_data.plan_block_exercise (id) ON DELETE CASCADE,
    CONSTRAINT plan_exercise_alternative_catalogue_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id),
    CONSTRAINT plan_exercise_alternative_order_nonnegative CHECK (order_index >= 0)
);

CREATE INDEX plan_exercise_alternative_catalogue_idx
    ON plan_data.plan_exercise_alternative (exercise_id, plan_block_exercise_id);

-- Rows exist only while `plan_block_exercise.detailed_mode` is true. In simple mode the number of
-- sets comes from `plan_block.rounds` and the parameters from `plan_block_exercise`; the effective
-- set list expands them on the fly (docs/23 §23.3, docs/05 §5.6).
CREATE TABLE plan_data.plan_set
(
    id                     UUID        NOT NULL,
    plan_block_exercise_id UUID        NOT NULL,
    order_index            INTEGER     NOT NULL,
    purpose                VARCHAR(16) NOT NULL,
    technique              VARCHAR(16) NOT NULL,
    to_failure             BOOLEAN     NOT NULL DEFAULT FALSE,
    forced_reps            BOOLEAN     NOT NULL DEFAULT FALSE,
    cheating               BOOLEAN     NOT NULL DEFAULT FALSE,
    CONSTRAINT plan_set_pk PRIMARY KEY (id),
    CONSTRAINT plan_set_exercise_fk FOREIGN KEY (plan_block_exercise_id)
        REFERENCES plan_data.plan_block_exercise (id) ON DELETE CASCADE,
    CONSTRAINT plan_set_order_range CHECK (order_index BETWEEN 0 AND 19),
    CONSTRAINT plan_set_purpose_valid CHECK (purpose IN ('WARMUP', 'WORKING')),
    CONSTRAINT plan_set_technique_valid CHECK (technique IN ('NORMAL', 'DROPSET', 'REST_PAUSE')),
    CONSTRAINT plan_set_order_uk UNIQUE (plan_block_exercise_id, order_index)
        DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX plan_set_exercise_idx ON plan_data.plan_set (plan_block_exercise_id, order_index);

CREATE TABLE plan_data.plan_set_step
(
    id           UUID    NOT NULL,
    plan_set_id  UUID    NOT NULL,
    order_index  INTEGER NOT NULL,
    weight_kg    NUMERIC(6, 2),
    reps         INTEGER,
    duration_sec INTEGER,
    distance_m   NUMERIC(8, 2),
    CONSTRAINT plan_set_step_pk PRIMARY KEY (id),
    CONSTRAINT plan_set_step_set_fk FOREIGN KEY (plan_set_id)
        REFERENCES plan_data.plan_set (id) ON DELETE CASCADE,
    -- docs/06 §6.8: at most five steps in one set.
    CONSTRAINT plan_set_step_order_range CHECK (order_index BETWEEN 0 AND 4),
    CONSTRAINT plan_set_step_weight_range CHECK (weight_kg IS NULL OR weight_kg BETWEEN 0 AND 500),
    CONSTRAINT plan_set_step_reps_range CHECK (reps IS NULL OR reps BETWEEN 1 AND 200),
    CONSTRAINT plan_set_step_duration_range CHECK (
        duration_sec IS NULL OR duration_sec BETWEEN 1 AND 86400
    ),
    CONSTRAINT plan_set_step_distance_range CHECK (
        distance_m IS NULL OR distance_m BETWEEN 0 AND 100000
    ),
    CONSTRAINT plan_set_step_order_uk UNIQUE (plan_set_id, order_index) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX plan_set_step_set_idx ON plan_data.plan_set_step (plan_set_id, order_index);
