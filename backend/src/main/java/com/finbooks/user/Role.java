package com.finbooks.user;

/** What a member may do in an organization. Stored by name (V12 ck_organization_members_role). */
public enum Role {
    /** Everything, including organization settings and team members. */
    ADMIN,
    /** Create and change records, but not settings or team members. */
    ACCOUNTANT,
    /** Read only. */
    VIEWER
}
