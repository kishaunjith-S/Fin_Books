package com.finbooks.security;

import java.time.Instant;

import com.finbooks.organization.Organization;
import com.finbooks.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One refresh token (V12): only its SHA-256 hash is stored, never the token itself. */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false)
    private Organization organization;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64, columnDefinition = "bpchar(64)")
    private String tokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    /** For Hibernate only. */
    protected RefreshToken() {
    }

    RefreshToken(User user, Organization organization, String tokenHash, Instant createdAt, Instant expiresAt) {
        this.user = user;
        this.organization = organization;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    boolean isRevoked() {
        return revokedAt != null;
    }

    boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    void revoke(Instant now) {
        this.revokedAt = now;
    }

    User getUser() {
        return user;
    }

    Organization getOrganization() {
        return organization;
    }

    Instant getRevokedAt() {
        return revokedAt;
    }
}
