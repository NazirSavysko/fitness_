CREATE TABLE auth_data.auth_account
(
    id                    UUID                     NOT NULL,
    email                 CITEXT                   NOT NULL,
    email_verified        BOOLEAN                  NOT NULL DEFAULT FALSE,
    password_hash         TEXT                     NOT NULL,
    status                VARCHAR(24)              NOT NULL,
    blocked_reason        TEXT,
    deletion_requested_at TIMESTAMP WITH TIME ZONE,
    external_subject      TEXT,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version               BIGINT                   NOT NULL DEFAULT 0,
    CONSTRAINT auth_account_pk PRIMARY KEY (id),
    CONSTRAINT auth_account_email_uk UNIQUE (email),
    CONSTRAINT auth_account_external_subject_uk UNIQUE (external_subject),
    CONSTRAINT auth_account_email_valid CHECK (
        char_length(email::TEXT) BETWEEN 3 AND 254 AND email::TEXT LIKE '%@%'
    ),
    -- Only the prefixed DelegatingPasswordEncoder format is accepted, never a bare hash.
    CONSTRAINT auth_account_password_hash_prefixed CHECK (password_hash LIKE '{%}%'),
    CONSTRAINT auth_account_status_valid CHECK (
        status IN ('PENDING_VERIFICATION', 'ACTIVE', 'BLOCKED', 'DELETION_REQUESTED', 'DELETED')
    ),
    CONSTRAINT auth_account_blocked_reason_present CHECK (
        (status = 'BLOCKED') = (blocked_reason IS NOT NULL)
    ),
    CONSTRAINT auth_account_deletion_requested_at_present CHECK (
        status <> 'DELETION_REQUESTED' OR deletion_requested_at IS NOT NULL
    )
);

CREATE TABLE auth_data.auth_account_role
(
    account_id UUID        NOT NULL,
    role       VARCHAR(16) NOT NULL,
    CONSTRAINT auth_account_role_pk PRIMARY KEY (account_id, role),
    CONSTRAINT auth_account_role_account_fk FOREIGN KEY (account_id)
        REFERENCES auth_data.auth_account (id) ON DELETE CASCADE,
    CONSTRAINT auth_account_role_valid CHECK (role IN ('USER', 'TRAINER', 'ADMIN'))
);

CREATE TABLE auth_data.auth_session
(
    id           UUID                     NOT NULL,
    account_id   UUID                     NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_used_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ip_address   TEXT,
    user_agent   TEXT,
    revoked_at   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT auth_session_pk PRIMARY KEY (id),
    CONSTRAINT auth_session_account_fk FOREIGN KEY (account_id)
        REFERENCES auth_data.auth_account (id) ON DELETE CASCADE,
    CONSTRAINT auth_session_user_agent_length CHECK (user_agent IS NULL OR char_length(user_agent) <= 512),
    CONSTRAINT auth_session_ip_address_length CHECK (ip_address IS NULL OR char_length(ip_address) <= 45)
);

CREATE INDEX auth_session_active_account_idx
    ON auth_data.auth_session (account_id, last_used_at DESC)
    WHERE revoked_at IS NULL;

CREATE TABLE auth_data.auth_refresh_token
(
    id         UUID                     NOT NULL,
    session_id UUID                     NOT NULL,
    token_hash BYTEA                    NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at    TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT auth_refresh_token_pk PRIMARY KEY (id),
    CONSTRAINT auth_refresh_token_session_fk FOREIGN KEY (session_id)
        REFERENCES auth_data.auth_session (id) ON DELETE CASCADE,
    CONSTRAINT auth_refresh_token_hash_length CHECK (octet_length(token_hash) = 32)
);

CREATE UNIQUE INDEX auth_refresh_token_hash_idx
    ON auth_data.auth_refresh_token (token_hash);

CREATE INDEX auth_refresh_token_session_idx
    ON auth_data.auth_refresh_token (session_id, expires_at DESC);

CREATE TABLE auth_data.auth_one_time_token
(
    id         UUID                     NOT NULL,
    account_id UUID                     NOT NULL,
    purpose    VARCHAR(24)              NOT NULL,
    token_hash BYTEA                    NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at    TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT auth_one_time_token_pk PRIMARY KEY (id),
    CONSTRAINT auth_one_time_token_account_fk FOREIGN KEY (account_id)
        REFERENCES auth_data.auth_account (id) ON DELETE CASCADE,
    CONSTRAINT auth_one_time_token_purpose_valid CHECK (
        purpose IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')
    ),
    CONSTRAINT auth_one_time_token_hash_length CHECK (octet_length(token_hash) = 32)
);

CREATE UNIQUE INDEX auth_one_time_token_hash_idx
    ON auth_data.auth_one_time_token (token_hash);

CREATE INDEX auth_one_time_token_account_purpose_idx
    ON auth_data.auth_one_time_token (account_id, purpose, created_at DESC);
