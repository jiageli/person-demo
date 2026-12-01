package com.personnel.controller;

import com.personnel.common.PageResponse;
import com.personnel.dto.AuditLogQuery;
import com.personnel.dto.AuditLogResponse;
import com.personnel.service.AuditLogService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    public PageResponse<AuditLogResponse> list(AuditLogQuery query) {
        return auditLogService.query(query);
    }
}
