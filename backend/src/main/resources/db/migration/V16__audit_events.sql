-- Phase 10b: the audit log (ADR 014). One row per change that matters: who, when, what.
-- Written by the app in the same transaction as the change itself, so a change that rolls
-- back leaves no audit row, and a change that commits always has one.

CREATE TABLE audit_events (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- CASCADE: the log belongs to its organization and goes with it.
    organization_id  BIGINT NOT NULL,

    -- Who did it. SET NULL: the row stays if that user is ever deleted ("a deleted user").
    user_id          BIGINT,

    action           VARCHAR(40) NOT NULL,
    entity_type      VARCHAR(20) NOT NULL,
    -- NULL when the record is gone (a deleted draft keeps its id here all the same).
    entity_id        BIGINT,
    -- A sentence a person reads ("Issued INV-0007 to Asha Traders for ₹1,180.00"), written at
    -- the time, so it stays true even after the record changes or is deleted.
    summary          VARCHAR(300) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_audit_events_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT fk_audit_events_user_id
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_audit_events_action CHECK (action ~ '^[A-Z_]+$'),
    CONSTRAINT ck_audit_events_entity_type CHECK (entity_type ~ '^[A-Z_]+$'),
    CONSTRAINT ck_audit_events_summary_not_blank CHECK (length(trim(summary)) > 0)
);

-- A log that can be edited proves nothing: rows are added, never changed. (Deleting the
-- organization still removes them, through the CASCADE above.)
CREATE FUNCTION audit_events_are_append_only() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_events rows cannot be changed';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_events_append_only
    BEFORE UPDATE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION audit_events_are_append_only();

-- The activity page: newest first, one organization at a time.
CREATE INDEX ix_audit_events_organization_created ON audit_events (organization_id, created_at DESC, id DESC);
