package com.moviebooking.service;

import com.moviebooking.entity.AuditLog;
import com.moviebooking.enums.AuditAction;
import com.moviebooking.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    @Async
    @Transactional
    public void log(Long userId, AuditAction action, String entityType, Long entityId, String details) {
        AuditLog auditLog = AuditLog.builder()
                .userId(userId)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .details(details)
                .build();
        auditLogRepository.save(auditLog);
        log.info("Audit log: userId={}, action={}, entityType={}, entityId={}",
                userId, action, entityType, entityId);
    }
}
