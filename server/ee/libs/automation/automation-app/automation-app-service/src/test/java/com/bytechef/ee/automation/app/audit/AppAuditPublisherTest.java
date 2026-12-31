/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.web.authentication.PlatformUserAuthentication;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.actuate.audit.AuditEvent;
import org.springframework.boot.actuate.audit.listener.AuditApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Test for {@link AppAuditPublisher}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppAuditPublisherTest {

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    private final TransactionTemplate transactionTemplate = new TransactionTemplate(new TestTransactionManager());

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void publishesAuditApplicationEventWithAppIdAndSystemPrincipalWhenNoUser() {
        AppAuditPublisher publisher = new AppAuditPublisherImpl(applicationEventPublisher);

        publisher.publish(AppAuditEvent.APP_CREATED, 5L, Map.of("name", "crm"));

        ArgumentCaptor<AuditApplicationEvent> captor = ArgumentCaptor.forClass(AuditApplicationEvent.class);

        verify(applicationEventPublisher).publishEvent(captor.capture());

        AuditEvent auditEvent = captor.getValue()
            .getAuditEvent();

        assertThat(auditEvent.getType()).isEqualTo("APP_CREATED");
        assertThat(auditEvent.getPrincipal()).isEqualTo("SYSTEM");
        assertThat(auditEvent.getData()).containsEntry("appId", "5")
            .containsEntry("name", "crm");
    }

    @Test
    void testAnEventOverMcpNamesItsOriginAndKey() {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(7L);
        apiKey.setSecretKey(String.valueOf(UUID.randomUUID()));

        McpApiKeyEntity mcpApiKeyEntity = new McpApiKeyEntity(apiKey, "maker", List.of());

        SecurityContextHolder.setContext(
            new SecurityContextImpl(new UsernamePasswordAuthenticationToken(mcpApiKeyEntity, "n/a", List.of())));

        AppAuditPublisher publisher = new AppAuditPublisherImpl(applicationEventPublisher);

        publisher.publish(AppAuditEvent.APP_SOURCE_SAVED, 5L);

        AuditEvent auditEvent = getPublishedAuditEvent();

        assertThat(auditEvent.getPrincipal()).isEqualTo("maker");
        assertThat(auditEvent.getData()).isEqualTo(Map.of("apiKeyId", 7L, "appId", "5", "origin", "MCP"));
    }

    @Test
    void testAnEventAfterAnMcpSignInNamesItsOrigin() {
        SecurityContextHolder.setContext(new SecurityContextImpl(new McpSignInToken("maker")));

        AppAuditPublisher publisher = new AppAuditPublisherImpl(applicationEventPublisher);

        publisher.publish(AppAuditEvent.APP_SOURCE_SAVED, 5L);

        AuditEvent auditEvent = getPublishedAuditEvent();

        assertThat(auditEvent.getData()).isEqualTo(Map.of("appId", "5", "origin", "MCP"));
    }

    @Test
    void testPublishAfterCommitWaitsForTheCommit() {
        AppAuditPublisher publisher = new AppAuditPublisherImpl(applicationEventPublisher);
        Map<String, Object> additionalData = new HashMap<>(Map.of("sha256", "abc"));

        Instant callEnd = Objects.requireNonNull(transactionTemplate.execute(transactionStatus -> {
            SecurityContextHolder.setContext(newSecurityContext("reader"));

            publisher.publishAfterCommit(AppAuditEvent.APP_SOURCE_SAVED, 5L, additionalData);

            Instant instant = Instant.now();

            SecurityContextHolder.setContext(newSecurityContext("somebody else"));
            additionalData.put("sha256", "changed");

            verifyNoInteractions(applicationEventPublisher);

            return instant;
        }));

        AuditEvent auditEvent = getPublishedAuditEvent();

        assertThat(auditEvent.getType()).isEqualTo("APP_SOURCE_SAVED");
        assertThat(auditEvent.getPrincipal()).isEqualTo("reader");
        assertThat(auditEvent.getTimestamp()).isBeforeOrEqualTo(callEnd);
        assertThat(auditEvent.getData()).isEqualTo(Map.of("appId", "5", "sha256", "abc"));
    }

    @Test
    void testPublishAfterCommitDropsTheEventOnRollback() {
        AppAuditPublisher publisher = new AppAuditPublisherImpl(applicationEventPublisher);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            publisher.publishAfterCommit(AppAuditEvent.APP_SOURCE_SAVED, 5L, Map.of());

            transactionStatus.setRollbackOnly();
        });

        verifyNoInteractions(applicationEventPublisher);
    }

    @Test
    void testPublishAfterCommitWithoutATransactionPublishesAtOnce() {
        AppAuditPublisher publisher = new AppAuditPublisherImpl(applicationEventPublisher);

        publisher.publishAfterCommit(AppAuditEvent.APP_SOURCE_SAVED, 5L, Map.of());

        verify(applicationEventPublisher).publishEvent(any(AuditApplicationEvent.class));

        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        transactionTemplate.executeWithoutResult(transactionStatus -> {
            publisher.publishAfterCommit(AppAuditEvent.APP_SOURCE_SAVED, 5L, Map.of());

            verify(applicationEventPublisher, times(2)).publishEvent(any(AuditApplicationEvent.class));
        });

        verify(applicationEventPublisher, times(2)).publishEvent(any(AuditApplicationEvent.class));
    }

    @Test
    void testFailureAfterTheCommitDoesNotReachTheCaller() {
        AppAuditPublisher publisher = new AppAuditPublisherImpl(applicationEventPublisher);

        doThrow(new IllegalStateException("The audit log is down")).when(applicationEventPublisher)
            .publishEvent(any(AuditApplicationEvent.class));

        assertThatCode(
            () -> transactionTemplate.executeWithoutResult(
                transactionStatus -> publisher.publishAfterCommit(
                    AppAuditEvent.APP_SOURCE_SAVED, 5L, Map.of()))).doesNotThrowAnyException();

        verify(applicationEventPublisher).publishEvent(any(AuditApplicationEvent.class));
    }

    private AuditEvent getPublishedAuditEvent() {
        ArgumentCaptor<AuditApplicationEvent> captor = ArgumentCaptor.forClass(AuditApplicationEvent.class);

        verify(applicationEventPublisher).publishEvent(captor.capture());

        AuditApplicationEvent auditApplicationEvent = captor.getValue();

        return auditApplicationEvent.getAuditEvent();
    }

    private static SecurityContext newSecurityContext(String login) {
        return new SecurityContextImpl(new UsernamePasswordAuthenticationToken(login, "n/a", List.of()));
    }

    private static class McpSignInToken extends UsernamePasswordAuthenticationToken
        implements PlatformUserAuthentication {

        McpSignInToken(String login) {
            super(login, "n/a", List.of());
        }
    }

    private static class TestTransactionManager extends AbstractPlatformTransactionManager {

        @Override
        protected void doBegin(Object transaction, TransactionDefinition transactionDefinition) {
            assertThat(transaction).isNotNull();
        }

        @Override
        protected void doCommit(DefaultTransactionStatus transactionStatus) {
            assertThat(transactionStatus.isRollbackOnly()).isFalse();
        }

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doRollback(DefaultTransactionStatus transactionStatus) {
            assertThat(transactionStatus.isCompleted()).isFalse();
        }
    }
}
