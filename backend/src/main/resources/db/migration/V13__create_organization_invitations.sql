-- Invitations to join an organization (Phase 7b). An admin invites an email with a role; the
-- app makes a one-time link. Only a SHA-256 hash of the link's token is stored, like refresh
-- tokens: reading this table does not let anyone join.

CREATE TABLE organization_invitations (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- CASCADE: invitations belong to their organization.
    organization_id  BIGINT NOT NULL,

    -- Stored trimmed and lower case, like users.email, so they can be compared directly.
    email            VARCHAR(254) NOT NULL,
    role             VARCHAR(15) NOT NULL,

    token_hash       CHAR(64) NOT NULL,

    -- Who sent it. SET NULL: the invitation still makes sense if that user is ever deleted.
    invited_by       BIGINT,

    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at       TIMESTAMPTZ NOT NULL,
    accepted_at      TIMESTAMPTZ,
    cancelled_at     TIMESTAMPTZ,

    CONSTRAINT fk_organization_invitations_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT fk_organization_invitations_invited_by
        FOREIGN KEY (invited_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT uq_organization_invitations_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_organization_invitations_token_hash_format CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_organization_invitations_email_normalized CHECK (email = lower(trim(email)) AND email LIKE '%_@_%'),
    CONSTRAINT ck_organization_invitations_role CHECK (role IN ('ADMIN', 'ACCOUNTANT', 'VIEWER')),
    -- An invitation ends one way: accepted or cancelled, never both.
    CONSTRAINT ck_organization_invitations_accepted_or_cancelled
        CHECK (accepted_at IS NULL OR cancelled_at IS NULL)
);

-- At most one open invitation per email in an organization. "Partial" index: only rows that
-- are neither accepted nor cancelled count, so the same person can be invited again later.
CREATE UNIQUE INDEX uq_organization_invitations_open_email
    ON organization_invitations (organization_id, email)
    WHERE accepted_at IS NULL AND cancelled_at IS NULL;
