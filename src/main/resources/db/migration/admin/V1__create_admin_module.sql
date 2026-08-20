-- Schema `admin` from docs/23-data-model.md §23.9: the journal of administrative actions, and
-- nothing else. This module owns exactly one table because it owns exactly one kind of data —
-- everything else an administrator touches belongs to the module that owns it (docs/20 §20.2).
--
-- What is NOT here is the point of the design: no message, no video link, no personal exercise, no
-- workout. docs/13 §13.2 keeps all of that out of an administrator's reach, and the log records the
-- identifier of the object acted upon and nothing more. That is also what makes docs/21 §21.1 work:
-- a deleted account leaves an identifier behind that no longer resolves to a person, so the entry
-- survives already anonymised and never has to be rewritten.

CREATE TABLE admin_data.admin_action_log
(
    id            UUID                     NOT NULL,
    admin_user_id UUID                     NOT NULL,
    action        VARCHAR(120)             NOT NULL,
    target_type   VARCHAR(48)              NOT NULL,
    target_id     UUID,
    reason        VARCHAR(1000),
    -- docs/23 §23.9 says `inet`. Stored as text for the same reason auth_session.ip_address is:
    -- Hibernate has no mapping for the PostgreSQL network types, and a column the ORM cannot read
    -- is a column nothing can show on the screen the log exists for.
    ip_address    VARCHAR(45),
    -- No database default: docs/31 decision 58. The entry is stamped from the injected clock.
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT admin_action_log_pk PRIMARY KEY (id),
    CONSTRAINT admin_action_log_action_not_blank CHECK (LENGTH(TRIM(action)) > 0),
    -- A reason is either given or absent; a blank one would satisfy "mandatory" while saying
    -- nothing, and docs/13 §13.4 wants the blocked person to be able to read it.
    CONSTRAINT admin_action_log_reason_not_blank CHECK (reason IS NULL OR LENGTH(TRIM(reason)) > 0)
);

-- The three ways the log is read: newest first, by administrator, and by the object acted on.
CREATE INDEX admin_action_log_recent_idx ON admin_data.admin_action_log (created_at DESC, id DESC);
CREATE INDEX admin_action_log_admin_idx ON admin_data.admin_action_log (admin_user_id, created_at DESC);
CREATE INDEX admin_action_log_target_idx ON admin_data.admin_action_log (target_id, created_at DESC);

-- docs/13 §13.3: the log is append-only, and that is enforced by the database rather than by the
-- application. A log an administrator can edit is not a log.
--
-- Two mechanisms, because one of them is not enough. The REVOKE stops any role that was granted
-- privileges on this table from modifying it; it does NOT stop the table's owner, and the
-- application usually connects as the owner of its own schema. The trigger is what actually holds:
-- it fires for everybody, owner and superuser alike.
REVOKE UPDATE, DELETE, TRUNCATE ON admin_data.admin_action_log FROM PUBLIC;

CREATE FUNCTION admin_data.reject_admin_log_mutation() RETURNS TRIGGER
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION
        'admin_data.admin_action_log is append-only; % is not permitted (docs/13 §13.3)', tg_op
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER admin_action_log_rejects_updates_and_deletes
    BEFORE UPDATE OR DELETE
    ON admin_data.admin_action_log
    FOR EACH ROW
EXECUTE FUNCTION admin_data.reject_admin_log_mutation();

CREATE TRIGGER admin_action_log_rejects_truncate
    BEFORE TRUNCATE
    ON admin_data.admin_action_log
    FOR EACH STATEMENT
EXECUTE FUNCTION admin_data.reject_admin_log_mutation();
