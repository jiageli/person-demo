package com.personnel.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.personnel.common.BizException;
import com.personnel.common.ErrorCode;
import com.personnel.common.PageResponse;
import com.personnel.common.RequestIdFilter;
import com.personnel.common.RequestIpUtils;
import com.personnel.common.TimeUtils;
import com.personnel.dto.AuditLogQuery;
import com.personnel.dto.AuditLogResponse;
import com.personnel.entity.AuditLog;
import com.personnel.mapper.AuditLogMapper;
import com.personnel.security.LoginUser;
import com.personnel.service.AuditLogService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class AuditLogServiceImpl extends ServiceImpl<AuditLogMapper, AuditLog> implements AuditLogService {

    private static final int DETAIL_MAX_LENGTH = 4000;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, String targetType, Long targetId, String detail) {
        AuditLog log = new AuditLog();
        LoginUser user = currentUser();
        if (user != null) {
            log.setActorId(user.getId());
            log.setActorUsername(user.getUsername());
        } else {
            log.setActorUsername("system");
        }
        log.setAction(action == null ? "UNKNOWN" : action.toUpperCase());
        log.setTargetType(targetType == null ? null : targetType.toUpperCase());
        log.setTargetId(targetId);
        if (detail != null && detail.length() > DETAIL_MAX_LENGTH) {
            detail = detail.substring(0, DETAIL_MAX_LENGTH);
        }
        log.setDetail(detail);
        log.setRequestId(RequestIdFilter.currentRequestId());
        log.setIp(currentIp());
        log.setCreatedAt(TimeUtils.now());
        baseMapper.insert(log);
    }

    @Override
    public PageResponse<AuditLogResponse> query(AuditLogQuery query) {
        int page = query.getPage();
        int size = query.getSize();
        if (page < 1 || size < 1) {
            throw new BizException(ErrorCode.VALIDATION_FAILED, "page 与 size 必须为正整数");
        }
        if (size > 100) {
            size = 100;
        }
        LambdaQueryWrapper<AuditLog> wrapper = Wrappers.lambdaQuery();
        if (StringUtils.hasText(query.getActor())) {
            wrapper.like(AuditLog::getActorUsername, query.getActor().trim());
        }
        if (StringUtils.hasText(query.getAction())) {
            wrapper.eq(AuditLog::getAction, query.getAction().trim().toUpperCase());
        }
        if (StringUtils.hasText(query.getTargetType())) {
            wrapper.eq(AuditLog::getTargetType, query.getTargetType().trim().toUpperCase());
        }
        if (query.getTargetId() != null) {
            wrapper.eq(AuditLog::getTargetId, query.getTargetId());
        }
        if (query.getFrom() != null) {
            wrapper.ge(AuditLog::getCreatedAt, query.getFrom());
        }
        if (query.getTo() != null) {
            wrapper.le(AuditLog::getCreatedAt, query.getTo());
        }
        wrapper.orderByDesc(AuditLog::getCreatedAt).orderByDesc(AuditLog::getId);
        IPage<AuditLog> result = baseMapper.selectPage(new Page<>(page, size), wrapper);
        List<AuditLogResponse> items = result.getRecords().stream()
                .map(this::toResponse).collect(Collectors.toList());
        return new PageResponse<>(items, result.getTotal(), page, size);
    }

    private AuditLogResponse toResponse(AuditLog log) {
        AuditLogResponse response = new AuditLogResponse();
        response.setId(log.getId());
        response.setActorId(log.getActorId());
        response.setActorUsername(log.getActorUsername());
        response.setAction(log.getAction());
        response.setTargetType(log.getTargetType());
        response.setTargetId(log.getTargetId());
        response.setDetail(log.getDetail());
        response.setRequestId(log.getRequestId());
        response.setIp(log.getIp());
        response.setCreatedAt(TimeUtils.toIsoOffset(log.getCreatedAt()));
        return response;
    }

    private LoginUser currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser) {
            return (LoginUser) authentication.getPrincipal();
        }
        return null;
    }

    private String currentIp() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        return RequestIpUtils.clientIp(attributes.getRequest());
    }
}
