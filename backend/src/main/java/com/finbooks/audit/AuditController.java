package com.finbooks.audit;

import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.finbooks.common.response.PageResponse;

/** GET /api/audit-events: the organization's activity, newest first. ADMIN only (SecurityConfig). */
@RestController
@RequestMapping("/api/audit-events")
public class AuditController {

    private final AuditLog auditLog;

    public AuditController(AuditLog auditLog) {
        this.auditLog = auditLog;
    }

    @GetMapping
    public PageResponse<AuditEventResponse> list(Pageable pageable) {
        return auditLog.list(pageable);
    }
}
