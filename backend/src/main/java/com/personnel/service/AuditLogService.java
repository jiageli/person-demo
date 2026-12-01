package com.personnel.service;

import com.personnel.common.PageResponse;
import com.personnel.dto.AuditLogQuery;
import com.personnel.dto.AuditLogResponse;

public interface AuditLogService {

    void record(String action, String targetType, Long targetId, String detail);

    PageResponse<AuditLogResponse> query(AuditLogQuery query);
}
