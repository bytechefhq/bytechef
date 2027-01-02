/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.audit;

import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.PlatformUserAuthentication;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.audit.AuditEvent;
import org.springframework.boot.actuate.audit.listener.AuditApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publishes audit events for app-lifecycle mutations.
 *
 * <p>
 * Failures must NOT propagate to callers: publishing is best-effort. If the security context cannot be resolved, the
 * principal falls back to {@code "SYSTEM"} rather than failing the surrounding business transaction.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class AppAuditPublisherImpl implements AppAuditPublisher {

    private static final Logger log = LoggerFactory.getLogger(AppAuditPublisherImpl.class);

    private static final String MCP_ORIGIN = "MCP";

    private final ApplicationEventPublisher applicationEventPublisher;

    public AppAuditPublisherImpl(ApplicationEventPublisher applicationEventPublisher) {
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Override
    public void publish(AppAuditEvent eventType, long appId) {
        publish(eventType, appId, Map.of());
    }

    @Override
    public void publish(AppAuditEvent eventType, long appId, Map<String, Object> additionalData) {
        applicationEventPublisher.publishEvent(toAuditApplicationEvent(eventType, appId, additionalData));
    }

    @Override
    public void publishAfterCommit(AppAuditEvent eventType, long appId, Map<String, Object> additionalData) {
        AuditApplicationEvent auditApplicationEvent = toAuditApplicationEvent(eventType, appId, additionalData);

        if (!TransactionSynchronizationManager.isActualTransactionActive() ||
            !TransactionSynchronizationManager.isSynchronizationActive()) {

            publishSafely(auditApplicationEvent, appId);

            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                publishSafely(auditApplicationEvent, appId);
            }
        });
    }

    private void publishSafely(AuditApplicationEvent auditApplicationEvent, long appId) {
        try {
            applicationEventPublisher.publishEvent(auditApplicationEvent);
        } catch (RuntimeException exception) {
            AuditEvent auditEvent = auditApplicationEvent.getAuditEvent();

            log.error("Could not publish audit event {} on app id={}", auditEvent.getType(), appId, exception);
        }
    }

    private static Map<String, Object> getOrigin() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (authentication == null) {
            return Map.of();
        }

        if (authentication.getPrincipal() instanceof McpApiKeyEntity mcpApiKeyEntity) {
            return Map.of("origin", MCP_ORIGIN, "apiKeyId", mcpApiKeyEntity.getApiKeyId());
        }

        return authentication instanceof PlatformUserAuthentication ? Map.of("origin", MCP_ORIGIN) : Map.of();
    }

    private static AuditApplicationEvent toAuditApplicationEvent(
        AppAuditEvent eventType, long appId, Map<String, Object> additionalData) {

        String principal;

        try {
            principal = SecurityUtils.fetchCurrentUserLogin()
                .orElse("SYSTEM");
        } catch (RuntimeException exception) {
            log.warn(
                "Could not resolve principal for audit event {} on app id={}, using SYSTEM",
                eventType, appId, exception);

            principal = "SYSTEM";
        }

        Map<String, Object> data = new HashMap<>();

        if (additionalData != null) {
            data.putAll(additionalData);
        }

        data.putIfAbsent("appId", String.valueOf(appId));
        data.putAll(getOrigin());

        return new AuditApplicationEvent(new AuditEvent(principal, eventType.name(), data));
    }
}
