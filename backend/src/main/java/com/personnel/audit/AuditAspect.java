package com.personnel.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personnel.dto.EmployeeResponse;
import com.personnel.dto.ExportResult;
import com.personnel.security.LoginUser;
import com.personnel.service.AuditLogService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审计切面：业务方法成功后统一写 audit_log。
 * 在事务切面之外执行，保证审计记录不受业务回滚影响（record 使用 REQUIRES_NEW）。
 */
@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class AuditAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditAspect.class);

    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    public AuditAspect(AuditLogService auditLogService, ObjectMapper objectMapper) {
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
    }

    @Around("@annotation(audited)")
    public Object around(ProceedingJoinPoint joinPoint, Audited audited) throws Throwable {
        Object result = joinPoint.proceed();
        try {
            Map<String, Object> detail = new LinkedHashMap<>();
            if (audited.includeArgs()) {
                detail.put("args", sanitizeArgs(joinPoint.getArgs()));
            }
            if ("ignore".equalsIgnoreCase(audited.resultRole())) {
                if (result instanceof ExportResult) {
                    detail.put("rowCount", ((ExportResult) result).getRowCount());
                }
            } else if (result != null) {
                detail.put(audited.resultRole(), sanitize(result));
            }
            Long targetId = resolveTargetId(result, joinPoint.getArgs());
            auditLogService.record(audited.action(), audited.targetType(), targetId,
                    objectMapper.writeValueAsString(detail));
        } catch (Exception ex) {
            log.error("write audit log failed action={} targetType={}",
                    audited.action(), audited.targetType(), ex);
        }
        return result;
    }

    private Long resolveTargetId(Object result, Object[] args) {
        if (result instanceof EmployeeResponse) {
            return ((EmployeeResponse) result).getId();
        }
        if (result instanceof ExportResult) {
            return null;
        }
        for (Object arg : args) {
            if (arg instanceof Long) {
                return (Long) arg;
            }
        }
        // 改密等以当前登录用户为对象的动作没有 Long 入参，用 principal id 作为 targetId
        for (Object arg : args) {
            if (arg instanceof LoginUser) {
                return ((LoginUser) arg).getId();
            }
        }
        return null;
    }

    private List<Object> sanitizeArgs(Object[] args) {
        List<Object> values = new ArrayList<>();
        for (Object arg : args) {
            if (arg == null || arg instanceof byte[] || arg instanceof ExportResult || arg instanceof LoginUser) {
                continue;
            }
            values.add(sanitize(arg));
        }
        return values;
    }

    private Object sanitize(Object value) {
        try {
            // 先序列化再反序列化，确保最终 detail 是合法 JSON 且去掉不可序列化对象
            String json = objectMapper.writeValueAsString(value);
            return objectMapper.readValue(json, Object.class);
        } catch (Exception ex) {
            return String.valueOf(value);
        }
    }
}
