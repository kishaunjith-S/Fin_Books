package com.finbooks.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    /**
     * Newest first, with each person's current name. "select new ..." builds the DTO straight
     * from the query (like a SQL row mapped to a Python dataclass): no entities are loaded.
     * LEFT JOIN: a row whose user was deleted still shows, with a null name.
     */
    @Query(value = """
            SELECT new com.finbooks.audit.AuditEventResponse(
                e.id, e.createdAt, u.fullName, e.action, e.entityType, e.entityId, e.summary)
            FROM AuditEvent e LEFT JOIN com.finbooks.user.User u ON u.id = e.userId
            WHERE e.organizationId = :organizationId
            ORDER BY e.createdAt DESC, e.id DESC
            """,
            countQuery = "SELECT count(e) FROM AuditEvent e WHERE e.organizationId = :organizationId")
    Page<AuditEventResponse> findPage(@Param("organizationId") Long organizationId, Pageable pageable);
}
