CREATE TABLE exercise_data.muscle_group
(
    id          UUID         NOT NULL,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(120) NOT NULL,
    body_part   VARCHAR(80),
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    order_index INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT muscle_group_pk PRIMARY KEY (id),
    CONSTRAINT muscle_group_code_uk UNIQUE (code),
    CONSTRAINT muscle_group_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT muscle_group_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT muscle_group_order_nonnegative CHECK (order_index >= 0)
);

CREATE INDEX muscle_group_active_order_idx
    ON exercise_data.muscle_group (active, order_index, id);

CREATE TABLE exercise_data.equipment
(
    id          UUID         NOT NULL,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(120) NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    order_index INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT equipment_pk PRIMARY KEY (id),
    CONSTRAINT equipment_code_uk UNIQUE (code),
    CONSTRAINT equipment_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT equipment_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT equipment_order_nonnegative CHECK (order_index >= 0)
);

CREATE INDEX equipment_active_order_idx
    ON exercise_data.equipment (active, order_index, id);

CREATE TABLE exercise_data.exercise
(
    id                UUID                     NOT NULL,
    external_id       VARCHAR(160),
    base_language     VARCHAR(35)              NOT NULL DEFAULT 'en',
    name              VARCHAR(120)             NOT NULL,
    description       VARCHAR(4000),
    common_mistakes   VARCHAR(2000),
    primary_muscle_id UUID                     NOT NULL,
    movement_type     VARCHAR(20),
    measurement_type  VARCHAR(20)              NOT NULL,
    character         VARCHAR(20),
    difficulty        VARCHAR(20),
    laterality        VARCHAR(20),
    image_media_id    UUID,
    is_custom         BOOLEAN                  NOT NULL,
    owner_user_id     UUID,
    is_hidden         BOOLEAN                  NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version           BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT exercise_pk PRIMARY KEY (id),
    CONSTRAINT exercise_external_id_uk UNIQUE (external_id),
    CONSTRAINT exercise_primary_muscle_fk FOREIGN KEY (primary_muscle_id)
        REFERENCES exercise_data.muscle_group (id),
    CONSTRAINT exercise_name_valid CHECK (char_length(btrim(name)) BETWEEN 2 AND 120),
    CONSTRAINT exercise_base_language_not_blank CHECK (btrim(base_language) <> ''),
    CONSTRAINT exercise_description_length CHECK (description IS NULL OR char_length(description) <= 4000),
    CONSTRAINT exercise_mistakes_length CHECK (common_mistakes IS NULL OR char_length(common_mistakes) <= 2000),
    CONSTRAINT exercise_movement_type_valid CHECK (
        movement_type IS NULL OR movement_type IN
        ('PRESS', 'PULL', 'SQUAT', 'HINGE', 'EXTENSION', 'FLEXION', 'ABDUCTION', 'TWIST', 'CARDIO')
    ),
    CONSTRAINT exercise_measurement_type_valid CHECK (
        measurement_type IN ('WEIGHT_REPS', 'REPS_ONLY', 'TIME', 'DISTANCE_TIME')
    ),
    CONSTRAINT exercise_character_valid CHECK (character IS NULL OR character IN ('COMPOUND', 'ISOLATION')),
    CONSTRAINT exercise_difficulty_valid CHECK (
        difficulty IS NULL OR difficulty IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')
    ),
    CONSTRAINT exercise_laterality_valid CHECK (
        laterality IS NULL OR laterality IN ('BILATERAL', 'UNILATERAL')
    ),
    CONSTRAINT exercise_distance_isolation_incompatible CHECK (
        NOT (measurement_type = 'DISTANCE_TIME' AND character = 'ISOLATION')
    ),
    CONSTRAINT exercise_unilateral_cardio_incompatible CHECK (
        NOT (laterality = 'UNILATERAL' AND movement_type = 'CARDIO')
    ),
    CONSTRAINT exercise_owner_kind_consistent CHECK (
        (is_custom = TRUE AND owner_user_id IS NOT NULL)
        OR (is_custom = FALSE AND owner_user_id IS NULL)
    ),
    CONSTRAINT exercise_timestamps_ordered CHECK (updated_at >= created_at),
    CONSTRAINT exercise_version_nonnegative CHECK (version >= 0)
);

CREATE INDEX exercise_visible_owner_idx
    ON exercise_data.exercise (is_hidden, owner_user_id, id);
CREATE INDEX exercise_primary_muscle_idx
    ON exercise_data.exercise (primary_muscle_id, is_hidden, id);
CREATE INDEX exercise_name_trgm_idx
    ON exercise_data.exercise USING GIN (lower(name) gin_trgm_ops);

CREATE TABLE exercise_data.exercise_secondary_muscle
(
    exercise_id     UUID NOT NULL,
    muscle_group_id UUID NOT NULL,
    CONSTRAINT exercise_secondary_muscle_pk PRIMARY KEY (exercise_id, muscle_group_id),
    CONSTRAINT exercise_secondary_muscle_exercise_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id) ON DELETE CASCADE,
    CONSTRAINT exercise_secondary_muscle_group_fk FOREIGN KEY (muscle_group_id)
        REFERENCES exercise_data.muscle_group (id)
);

CREATE INDEX exercise_secondary_muscle_group_idx
    ON exercise_data.exercise_secondary_muscle (muscle_group_id, exercise_id);

CREATE TABLE exercise_data.exercise_equipment
(
    exercise_id UUID NOT NULL,
    equipment_id UUID NOT NULL,
    CONSTRAINT exercise_equipment_pk PRIMARY KEY (exercise_id, equipment_id),
    CONSTRAINT exercise_equipment_exercise_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id) ON DELETE CASCADE,
    CONSTRAINT exercise_equipment_equipment_fk FOREIGN KEY (equipment_id)
        REFERENCES exercise_data.equipment (id)
);

CREATE INDEX exercise_equipment_equipment_idx
    ON exercise_data.exercise_equipment (equipment_id, exercise_id);

CREATE TABLE exercise_data.exercise_video_link
(
    id            UUID          NOT NULL,
    exercise_id   UUID          NOT NULL,
    original_url  VARCHAR(2048) NOT NULL,
    provider      VARCHAR(16)   NOT NULL,
    video_key     VARCHAR(160)  NOT NULL,
    start_seconds INTEGER,
    title         VARCHAR(120),
    order_index   INTEGER       NOT NULL,
    CONSTRAINT exercise_video_link_pk PRIMARY KEY (id),
    CONSTRAINT exercise_video_link_exercise_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id) ON DELETE CASCADE,
    CONSTRAINT exercise_video_provider_valid CHECK (provider IN ('YOUTUBE', 'VIMEO')),
    CONSTRAINT exercise_video_key_not_blank CHECK (btrim(video_key) <> ''),
    CONSTRAINT exercise_video_start_nonnegative CHECK (start_seconds IS NULL OR start_seconds >= 0),
    CONSTRAINT exercise_video_order_range CHECK (order_index BETWEEN 0 AND 2),
    CONSTRAINT exercise_video_order_uk UNIQUE (exercise_id, order_index)
);

CREATE TABLE exercise_data.exercise_alternative
(
    exercise_id             UUID    NOT NULL,
    alternative_exercise_id UUID    NOT NULL,
    order_index             INTEGER NOT NULL,
    CONSTRAINT exercise_alternative_pk PRIMARY KEY (exercise_id, alternative_exercise_id),
    CONSTRAINT exercise_alternative_order_uk UNIQUE (exercise_id, order_index),
    CONSTRAINT exercise_alternative_not_self CHECK (exercise_id <> alternative_exercise_id),
    CONSTRAINT exercise_alternative_exercise_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id) ON DELETE CASCADE,
    CONSTRAINT exercise_alternative_target_fk FOREIGN KEY (alternative_exercise_id)
        REFERENCES exercise_data.exercise (id)
);

CREATE INDEX exercise_alternative_target_idx
    ON exercise_data.exercise_alternative (alternative_exercise_id, exercise_id);

CREATE TABLE exercise_data.exercise_favorite
(
    user_id     UUID                     NOT NULL,
    exercise_id UUID                     NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT exercise_favorite_pk PRIMARY KEY (user_id, exercise_id),
    CONSTRAINT exercise_favorite_exercise_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id) ON DELETE CASCADE
);

CREATE INDEX exercise_favorite_exercise_idx
    ON exercise_data.exercise_favorite (exercise_id, user_id);

CREATE TABLE exercise_data.exercise_submission
(
    id             UUID                     NOT NULL,
    exercise_id    UUID                     NOT NULL,
    author_user_id UUID                     NOT NULL,
    status         VARCHAR(16)              NOT NULL,
    reviewed_by    UUID,
    reviewed_at    TIMESTAMP WITH TIME ZONE,
    reject_reason  VARCHAR(1000),
    created_common_exercise_id UUID,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version        BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT exercise_submission_pk PRIMARY KEY (id),
    CONSTRAINT exercise_submission_exercise_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id),
    CONSTRAINT exercise_submission_common_fk FOREIGN KEY (created_common_exercise_id)
        REFERENCES exercise_data.exercise (id),
    CONSTRAINT exercise_submission_status_valid CHECK (
        status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'WITHDRAWN')
    ),
    CONSTRAINT exercise_submission_review_consistent CHECK (
        (status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL AND reject_reason IS NULL)
        OR (status = 'WITHDRAWN' AND reviewed_by IS NULL AND reviewed_at IS NULL AND reject_reason IS NULL)
        OR (status = 'ACCEPTED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
            AND reject_reason IS NULL AND created_common_exercise_id IS NOT NULL)
        OR (status = 'REJECTED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
            AND reject_reason IS NOT NULL AND created_common_exercise_id IS NULL)
    ),
    CONSTRAINT exercise_submission_timestamps_ordered CHECK (updated_at >= created_at),
    CONSTRAINT exercise_submission_version_nonnegative CHECK (version >= 0)
);

CREATE UNIQUE INDEX exercise_submission_one_pending_idx
    ON exercise_data.exercise_submission (exercise_id)
    WHERE status = 'PENDING';
CREATE INDEX exercise_submission_admin_queue_idx
    ON exercise_data.exercise_submission (status, created_at, id);
CREATE INDEX exercise_submission_author_history_idx
    ON exercise_data.exercise_submission (author_user_id, created_at DESC, id DESC);

CREATE TABLE exercise_data.exercise_translation
(
    exercise_id    UUID          NOT NULL,
    language_tag   VARCHAR(35)   NOT NULL,
    name           VARCHAR(120)  NOT NULL,
    description    VARCHAR(4000),
    common_mistakes VARCHAR(2000),
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT exercise_translation_pk PRIMARY KEY (exercise_id, language_tag),
    CONSTRAINT exercise_translation_exercise_fk FOREIGN KEY (exercise_id)
        REFERENCES exercise_data.exercise (id) ON DELETE CASCADE,
    CONSTRAINT exercise_translation_language_not_blank CHECK (btrim(language_tag) <> ''),
    CONSTRAINT exercise_translation_name_valid CHECK (char_length(btrim(name)) BETWEEN 2 AND 120),
    CONSTRAINT exercise_translation_description_length CHECK (
        description IS NULL OR char_length(description) <= 4000
    ),
    CONSTRAINT exercise_translation_mistakes_length CHECK (
        common_mistakes IS NULL OR char_length(common_mistakes) <= 2000
    )
);

CREATE INDEX exercise_translation_name_trgm_idx
    ON exercise_data.exercise_translation USING GIN (lower(name) gin_trgm_ops);
