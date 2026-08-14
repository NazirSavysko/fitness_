CREATE TABLE user_data.user_profile
(
    id               UUID                     NOT NULL,
    first_name       VARCHAR(100),
    last_name        VARCHAR(100),
    birth_date       DATE,
    gender           VARCHAR(16)              NOT NULL DEFAULT 'UNSPECIFIED',
    height_cm        NUMERIC(5, 2),
    experience_level VARCHAR(16),
    goal             VARCHAR(16),
    activity_level   VARCHAR(16),
    photo_media_id   UUID,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version          BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT user_profile_pk PRIMARY KEY (id),
    CONSTRAINT user_profile_first_name_not_blank CHECK (first_name IS NULL OR btrim(first_name) <> ''),
    CONSTRAINT user_profile_last_name_not_blank CHECK (last_name IS NULL OR btrim(last_name) <> ''),
    CONSTRAINT user_profile_gender_valid CHECK (gender IN ('MALE', 'FEMALE', 'UNSPECIFIED')),
    CONSTRAINT user_profile_height_range CHECK (height_cm IS NULL OR height_cm BETWEEN 50 AND 300),
    CONSTRAINT user_profile_experience_level_valid CHECK (
        experience_level IS NULL OR experience_level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')
    ),
    CONSTRAINT user_profile_goal_valid CHECK (
        goal IS NULL OR goal IN ('MUSCLE', 'WEIGHT_LOSS', 'STRENGTH', 'ENDURANCE', 'MAINTENANCE')
    ),
    CONSTRAINT user_profile_activity_level_valid CHECK (
        activity_level IS NULL OR activity_level IN ('LOW', 'MEDIUM', 'HIGH')
    ),
    CONSTRAINT user_profile_timestamps_ordered CHECK (updated_at >= created_at),
    CONSTRAINT user_profile_version_nonnegative CHECK (version >= 0)
);

CREATE TABLE user_data.user_settings
(
    user_id            UUID                     NOT NULL,
    language           VARCHAR(35)              NOT NULL DEFAULT 'en',
    timezone           VARCHAR(64)              NOT NULL DEFAULT 'UTC',
    weight_unit        VARCHAR(8)               NOT NULL DEFAULT 'KG',
    length_unit        VARCHAR(8)               NOT NULL DEFAULT 'CM',
    rest_timer_sound   BOOLEAN                  NOT NULL DEFAULT TRUE,
    rest_timer_vibrate BOOLEAN                  NOT NULL DEFAULT TRUE,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version            BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT user_settings_pk PRIMARY KEY (user_id),
    CONSTRAINT user_settings_profile_fk FOREIGN KEY (user_id)
        REFERENCES user_data.user_profile (id) ON DELETE CASCADE,
    CONSTRAINT user_settings_language_not_blank CHECK (btrim(language) <> ''),
    CONSTRAINT user_settings_timezone_not_blank CHECK (btrim(timezone) <> ''),
    CONSTRAINT user_settings_weight_unit_valid CHECK (weight_unit IN ('KG', 'LB')),
    CONSTRAINT user_settings_length_unit_valid CHECK (length_unit IN ('CM', 'IN')),
    CONSTRAINT user_settings_version_nonnegative CHECK (version >= 0)
);

CREATE TABLE user_data.user_weight_measurement
(
    id          UUID                     NOT NULL,
    user_id     UUID                     NOT NULL,
    weight_kg   NUMERIC(6, 3)            NOT NULL,
    measured_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT user_weight_measurement_pk PRIMARY KEY (id),
    CONSTRAINT user_weight_measurement_profile_fk FOREIGN KEY (user_id)
        REFERENCES user_data.user_profile (id) ON DELETE CASCADE,
    CONSTRAINT user_weight_measurement_weight_range CHECK (weight_kg > 0 AND weight_kg <= 500)
);

CREATE INDEX user_weight_measurement_history_idx
    ON user_data.user_weight_measurement (user_id, measured_at DESC, id DESC);

CREATE TABLE user_data.trainer_profile
(
    user_id           UUID                     NOT NULL,
    about             VARCHAR(2000),
    experience_years  INTEGER,
    education         VARCHAR(2000),
    accepting_clients BOOLEAN                  NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version           BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT trainer_profile_pk PRIMARY KEY (user_id),
    CONSTRAINT trainer_profile_user_fk FOREIGN KEY (user_id)
        REFERENCES user_data.user_profile (id) ON DELETE CASCADE,
    CONSTRAINT trainer_profile_experience_range CHECK (experience_years IS NULL OR experience_years BETWEEN 0 AND 80),
    CONSTRAINT trainer_profile_timestamps_ordered CHECK (updated_at >= created_at),
    CONSTRAINT trainer_profile_version_nonnegative CHECK (version >= 0)
);

CREATE INDEX trainer_profile_accepting_clients_idx
    ON user_data.trainer_profile (accepting_clients)
    WHERE accepting_clients = TRUE;

CREATE TABLE user_data.trainer_specialization_catalog
(
    id         UUID         NOT NULL,
    code       VARCHAR(64)  NOT NULL,
    name       VARCHAR(100) NOT NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    sort_order INTEGER      NOT NULL,
    CONSTRAINT trainer_specialization_catalog_pk PRIMARY KEY (id),
    CONSTRAINT trainer_specialization_catalog_code_uk UNIQUE (code),
    CONSTRAINT trainer_specialization_catalog_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT trainer_specialization_catalog_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT trainer_specialization_catalog_sort_order_nonnegative CHECK (sort_order >= 0)
);

CREATE INDEX trainer_specialization_catalog_active_order_idx
    ON user_data.trainer_specialization_catalog (active, sort_order, id);

CREATE TABLE user_data.trainer_profile_specialization
(
    trainer_user_id  UUID NOT NULL,
    specialization_id UUID NOT NULL,
    CONSTRAINT trainer_profile_specialization_pk PRIMARY KEY (trainer_user_id, specialization_id),
    CONSTRAINT trainer_profile_specialization_trainer_fk FOREIGN KEY (trainer_user_id)
        REFERENCES user_data.trainer_profile (user_id) ON DELETE CASCADE,
    CONSTRAINT trainer_profile_specialization_catalog_fk FOREIGN KEY (specialization_id)
        REFERENCES user_data.trainer_specialization_catalog (id)
);

CREATE INDEX trainer_profile_specialization_catalog_idx
    ON user_data.trainer_profile_specialization (specialization_id, trainer_user_id);

CREATE TABLE user_data.trainer_link
(
    id              UUID          NOT NULL,
    trainer_user_id UUID          NOT NULL,
    url             VARCHAR(2048) NOT NULL,
    title           VARCHAR(120),
    sort_order      INTEGER       NOT NULL,
    CONSTRAINT trainer_link_pk PRIMARY KEY (id),
    CONSTRAINT trainer_link_trainer_fk FOREIGN KEY (trainer_user_id)
        REFERENCES user_data.trainer_profile (user_id) ON DELETE CASCADE,
    CONSTRAINT trainer_link_url_valid CHECK (url ~* '^https?://[^[:space:]]+$'),
    CONSTRAINT trainer_link_sort_order_range CHECK (sort_order BETWEEN 0 AND 4),
    CONSTRAINT trainer_link_order_uk UNIQUE (trainer_user_id, sort_order)
);

CREATE INDEX trainer_link_trainer_order_idx
    ON user_data.trainer_link (trainer_user_id, sort_order, id);
