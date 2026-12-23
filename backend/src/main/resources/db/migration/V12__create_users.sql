-- Users, their memberships in organizations, and refresh tokens (Phase 7).

CREATE TABLE users (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- Stored trimmed and in lower case, so "Asha@Example.com" and "asha@example.com"
    -- are one account. The check makes sure nothing else is ever stored.
    email               VARCHAR(254) NOT NULL,

    -- A hash, never the password: "{bcrypt}$2a$10$..." (the prefix names the algorithm,
    -- so it can be changed later without breaking existing hashes).
    password_hash       VARCHAR(100) NOT NULL,

    full_name           VARCHAR(100) NOT NULL,

    -- An inactive user cannot log in or refresh (managed by admins in Phase 7b).
    active              BOOLEAN NOT NULL DEFAULT TRUE,

    -- Wrong passwords in a row; after 5 the account is locked until locked_until.
    failed_login_count  SMALLINT NOT NULL DEFAULT 0,
    locked_until        TIMESTAMPTZ,

    last_login_at       TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_users_email_normalized CHECK (email = lower(trim(email)) AND email LIKE '%_@_%'),
    CONSTRAINT ck_users_full_name_not_blank CHECK (length(trim(full_name)) > 0),
    CONSTRAINT ck_users_failed_login_count_not_negative CHECK (failed_login_count >= 0)
);

CREATE UNIQUE INDEX uq_users_email ON users (email);

-- Which organizations a user belongs to, and as what. One row per (organization, user).
CREATE TABLE organization_members (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- RESTRICT: an organization with members cannot be deleted by accident.
    organization_id  BIGINT NOT NULL,
    -- CASCADE: a membership belongs to its user.
    user_id          BIGINT NOT NULL,

    -- ADMIN: everything; ACCOUNTANT: records but not settings or team; VIEWER: read only.
    role             VARCHAR(15) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_organization_members_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_organization_members_user_id
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_organization_members_organization_id_user_id UNIQUE (organization_id, user_id),
    CONSTRAINT ck_organization_members_role CHECK (role IN ('ADMIN', 'ACCOUNTANT', 'VIEWER'))
);

-- "Which organizations is this user in?" (at login). The unique constraint above already
-- indexes (organization_id, user_id), which serves "who is in this organization?".
CREATE INDEX ix_organization_members_user_id ON organization_members (user_id);

-- Long-lived tokens that get a new short-lived access token. Only a SHA-256 hash is
-- stored: someone who reads this table still cannot use the tokens.
CREATE TABLE refresh_tokens (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id          BIGINT NOT NULL,
    organization_id  BIGINT NOT NULL,

    -- 64 hex characters = 32 bytes of SHA-256.
    token_hash       CHAR(64) NOT NULL,

    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at       TIMESTAMPTZ NOT NULL,

    -- Set when the token is used (it is replaced by a new one) or on logout. A revoked
    -- token that comes back was copied by someone: every session of that user is ended.
    revoked_at       TIMESTAMPTZ,

    CONSTRAINT fk_refresh_tokens_user_id
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_refresh_tokens_organization_id
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT uq_refresh_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_refresh_tokens_token_hash_format CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_refresh_tokens_expires_after_created CHECK (expires_at > created_at)
);

-- "Revoke every session of this user."
CREATE INDEX ix_refresh_tokens_user_id ON refresh_tokens (user_id);
CREATE INDEX ix_refresh_tokens_organization_id ON refresh_tokens (organization_id);
