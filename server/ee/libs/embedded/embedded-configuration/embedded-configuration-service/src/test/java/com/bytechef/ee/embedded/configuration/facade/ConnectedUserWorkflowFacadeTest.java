/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConfirmationTokenService;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowDetailsResolver;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowReference;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowTarget;
import com.bytechef.ee.embedded.configuration.exception.ConnectedUserWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ConnectedUserWorkflowFacadeTest {

    private static final ConnectedUserWorkflowTarget CONNECTED_USER_WORKFLOW_TARGET = new ConnectedUserWorkflowTarget(
        "group-1", "acme/v1/notify");
    private static final Instant NOW = Instant.parse("2026-12-13T10:15:30Z");
    private static final String PROMPT = "Post new leads to Slack";
    private static final long TIMEOUT_SECONDS = 10;

    private final ConnectedUserWorkflowDetailsResolver connectedUserWorkflowDetailsResolver =
        mock(ConnectedUserWorkflowDetailsResolver.class);
    private final ConnectedUserProjectFacade connectedUserProjectFacade = mock(ConnectedUserProjectFacade.class);
    private final ConnectedUserProjectService connectedUserProjectService = mock(ConnectedUserProjectService.class);
    private final PlatformTransactionManager platformTransactionManager = mock(PlatformTransactionManager.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);

    private final MutableClock clock = new MutableClock(NOW);
    private ConnectedUserWorkflowFacade connectedUserWorkflowFacade;
    private ConnectedUserRun connectedUserRun;

    @BeforeEach
    void beforeEach() {
        connectedUserWorkflowFacade = createConnectedUserWorkflowFacade(1);

        connectedUserRun = new ConnectedUserRun(42L, "user-1", Environment.PRODUCTION, "agent-uuid");

        when(platformTransactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    }

    @Test
    void testBuildRefusedWhileAnotherGenerationRunsAndAllowedAfterIt() throws Exception {
        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        when(connectedUserProjectFacade.createProjectWorkflow(anyString(), anyString(), anyString(), any(),
            anyBoolean()))
                .thenAnswer(invocation -> {
                    startedLatch.countDown();

                    if (!releaseLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("The test never released the generation");
                    }

                    throw new IllegalStateException("Generation failed");
                });

        CompletableFuture<Void> firstBuildFuture = CompletableFuture.runAsync(
            () -> connectedUserWorkflowFacade.build(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, PROMPT));

        assertThat(startedLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        ConnectedUserRun otherConnectedUserRun = new ConnectedUserRun(
            43L, "user-2", Environment.PRODUCTION, "agent-uuid");

        assertThatThrownBy(
            () -> connectedUserWorkflowFacade.build(otherConnectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                    assertThat(configurationException.getErrorKey())
                        .isEqualTo(ConnectedUserWorkflowErrorType.LIMIT_REACHED.getErrorKey());
                    assertThat(configurationException.getMessage())
                        .isEqualTo("Too many workflows are being built right now. Try again in a minute.");
                });

        releaseLatch.countDown();

        assertThatThrownBy(() -> firstBuildFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            .hasRootCauseMessage("Generation failed");

        assertThatThrownBy(
            () -> connectedUserWorkflowFacade.build(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Generation failed");

        verify(connectedUserProjectFacade, times(2)).createProjectWorkflow(
            anyString(), anyString(), anyString(), any(), anyBoolean());
    }

    @Test
    void testConfirmedDeleteIsRefusedWhileAnotherChangeRuns() throws Exception {
        ConnectedUserWorkflowFacade twoGenerationsConnectedUserWorkflowFacade = createConnectedUserWorkflowFacade(2);

        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        when(connectedUserProjectFacade.createProjectWorkflow(anyString(), anyString(), anyString(), any(),
            anyBoolean()))
                .thenAnswer(invocation -> {
                    startedLatch.countDown();

                    if (!releaseLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("The test never released the generation");
                    }

                    throw new IllegalStateException("Generation failed");
                });

        CompletableFuture<Void> buildFuture = CompletableFuture.runAsync(
            () -> twoGenerationsConnectedUserWorkflowFacade.build(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET,
                PROMPT));

        assertThat(startedLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(
            () -> twoGenerationsConnectedUserWorkflowFacade.delete(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, "workflow-uuid", "confirmation-token"))
                    .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> assertThat(
                        configurationException.getMessage())
                            .isEqualTo("Another workflow change is still running. Try again in a minute."));

        releaseLatch.countDown();

        assertThatThrownBy(() -> buildFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            .hasRootCauseMessage("Generation failed");

        verify(connectedUserProjectFacade, never()).deleteProjectWorkflow(
            "user-1", "workflow-uuid", Environment.PRODUCTION);
    }

    @Test
    void testSecondChangeOfTheSameUserIsRefusedWhileOneRuns() throws Exception {
        ConnectedUserWorkflowFacade twoGenerationsConnectedUserWorkflowFacade = createConnectedUserWorkflowFacade(2);

        CountDownLatch startedLatch = new CountDownLatch(1);
        CountDownLatch releaseLatch = new CountDownLatch(1);

        when(connectedUserProjectFacade.createProjectWorkflow(anyString(), anyString(), anyString(), any(),
            anyBoolean()))
                .thenAnswer(invocation -> {
                    startedLatch.countDown();

                    if (!releaseLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("The test never released the generation");
                    }

                    throw new IllegalStateException("Generation failed");
                });

        CompletableFuture<Void> firstBuildFuture = CompletableFuture.runAsync(
            () -> twoGenerationsConnectedUserWorkflowFacade.build(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET,
                PROMPT));

        assertThat(startedLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(
            () -> twoGenerationsConnectedUserWorkflowFacade.update(
                connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, "workflow-uuid", "Make it Monday"))
                    .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                        assertThat(configurationException.getErrorKey())
                            .isEqualTo(ConnectedUserWorkflowErrorType.LIMIT_REACHED.getErrorKey());
                        assertThat(configurationException.getMessage())
                            .isEqualTo("Another workflow change is still running. Try again in a minute.");
                    });

        ConnectedUserRun otherConnectedUserRun = new ConnectedUserRun(
            43L, "user-2", Environment.PRODUCTION, "agent-uuid");

        releaseLatch.countDown();

        assertThatThrownBy(() -> firstBuildFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            .hasRootCauseMessage("Generation failed");

        assertThatThrownBy(
            () -> twoGenerationsConnectedUserWorkflowFacade.build(otherConnectedUserRun, CONNECTED_USER_WORKFLOW_TARGET,
                PROMPT))
                    .hasMessage("Generation failed");
    }

    @Test
    void testEnableLocksTheUserInsideItsTransaction() {
        assertThatThrownBy(
            () -> connectedUserWorkflowFacade.enable(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, "workflow-uuid",
                "token"))
                    .isInstanceOf(ConfigurationException.class);

        InOrder inOrder = inOrder(platformTransactionManager, connectedUserProjectService);

        inOrder.verify(platformTransactionManager)
            .getTransaction(any());
        inOrder.verify(connectedUserProjectService)
            .lockConnectedUser("user-1", Environment.PRODUCTION);
        inOrder.verify(platformTransactionManager)
            .rollback(any());
    }

    @Test
    void testDailyLimitIsCheckedAgainUnderTheUserLock() {
        ConnectedUserWorkflowFacade dailyLimitedConnectedUserWorkflowFacade = createConnectedUserWorkflowFacade(1, 1);

        ConnectedUserWorkflowReference builtTodayConnectedUserWorkflowReference = new ConnectedUserWorkflowReference(
            "other-uuid", "other-workflow", 1L, 2L, "group-1", false, NOW);

        Workflow workflow = mock(Workflow.class);

        when(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun))
            .thenReturn(List.of())
            .thenReturn(List.of(builtTodayConnectedUserWorkflowReference));
        when(connectedUserProjectFacade.createProjectWorkflow(anyString(), anyString(), anyString(), any(),
            anyBoolean()))
                .thenReturn("workflow-uuid");
        when(projectWorkflowService.getLastWorkflowId("workflow-uuid")).thenReturn("workflow-1");
        when(workflowService.getWorkflow("workflow-1")).thenReturn(workflow);
        when(workflow.getDefinition()).thenReturn("{\"tasks\":[]}");

        assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.build(connectedUserRun,
            CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> assertThat(
                    configurationException.getErrorKey())
                        .isEqualTo(ConnectedUserWorkflowErrorType.LIMIT_REACHED.getErrorKey()));

        InOrder inOrder = inOrder(connectedUserProjectService, connectedUserWorkflowDetailsResolver);

        inOrder.verify(connectedUserProjectService)
            .lockConnectedUser("user-1", Environment.PRODUCTION);
        inOrder.verify(connectedUserWorkflowDetailsResolver)
            .getConnectedUserWorkflows(connectedUserRun);

        verify(connectedUserProjectFacade, never()).publishProjectWorkflow(anyString(), anyString(), anyString(),
            anyLong());
        verify(connectedUserProjectFacade).deleteProjectWorkflow("user-1", "workflow-uuid", Environment.PRODUCTION);
    }

    @Test
    void testFailedBuildCountsTowardTheDailyLimit() {
        ConnectedUserWorkflowFacade dailyLimitedConnectedUserWorkflowFacade = createConnectedUserWorkflowFacade(1, 1);

        when(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)).thenReturn(List.of());
        when(connectedUserProjectFacade.createProjectWorkflow(anyString(), anyString(), anyString(), any(),
            anyBoolean()))
                .thenThrow(new IllegalStateException("Generation failed"));

        assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.build(connectedUserRun,
            CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                .hasMessage("Generation failed");

        assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.build(connectedUserRun,
            CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> assertThat(
                    configurationException.getErrorKey())
                        .isEqualTo(ConnectedUserWorkflowErrorType.LIMIT_REACHED.getErrorKey()));

        verify(connectedUserProjectFacade, times(1)).createProjectWorkflow(
            anyString(), anyString(), anyString(), any(), anyBoolean());
    }

    @Test
    void testUpdateCountsTowardTheDailyLimit() {
        ConnectedUserWorkflowFacade dailyLimitedConnectedUserWorkflowFacade = createConnectedUserWorkflowFacade(1, 1);

        when(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)).thenReturn(List.of());
        when(connectedUserProjectFacade.createProjectWorkflow(anyString(), anyString(), anyString(), any(),
            anyBoolean()))
                .thenThrow(new IllegalStateException("Generation failed"));

        assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.build(connectedUserRun,
            CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                .hasMessage("Generation failed");

        ConnectedUserWorkflowReference connectedUserWorkflowReference = new ConnectedUserWorkflowReference(
            "workflow-uuid", "workflow-1", 1L, 2L, "group-1", false, NOW.minus(2, ChronoUnit.DAYS));

        when(connectedUserWorkflowDetailsResolver.fetchConnectedUserWorkflow(connectedUserRun, "workflow-uuid"))
            .thenReturn(Optional.of(connectedUserWorkflowReference));

        assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.update(
            connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, "workflow-uuid", "Make it Monday"))
                .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> assertThat(
                    configurationException.getErrorKey())
                        .isEqualTo(ConnectedUserWorkflowErrorType.LIMIT_REACHED.getErrorKey()));
    }

    @Test
    void testDailyLimitIsCountedPerTenant() {
        ConnectedUserWorkflowFacade dailyLimitedConnectedUserWorkflowFacade = createConnectedUserWorkflowFacade(1, 1);

        when(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)).thenReturn(List.of());
        when(connectedUserProjectFacade.createProjectWorkflow(anyString(), anyString(), anyString(), any(),
            anyBoolean()))
                .thenThrow(new IllegalStateException("Generation failed"));

        try {
            TenantContext.setCurrentTenantId("000001");

            assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.build(connectedUserRun,
                CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                    .hasMessage("Generation failed");

            TenantContext.setCurrentTenantId("000002");

            assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.build(connectedUserRun,
                CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                    .hasMessage("Generation failed");
        } finally {
            TenantContext.resetCurrentTenantId();
        }
    }

    @Test
    void testDailyLimitStartsOverTheNextDay() {
        ConnectedUserWorkflowFacade dailyLimitedConnectedUserWorkflowFacade = createConnectedUserWorkflowFacade(1, 1);

        when(connectedUserWorkflowDetailsResolver.getConnectedUserWorkflows(connectedUserRun)).thenReturn(List.of());
        when(connectedUserProjectFacade.createProjectWorkflow(anyString(), anyString(), anyString(), any(),
            anyBoolean()))
                .thenThrow(new IllegalStateException("Generation failed"));

        assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.build(connectedUserRun,
            CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                .hasMessage("Generation failed");

        clock.setInstant(NOW.plus(1, ChronoUnit.DAYS));

        assertThatThrownBy(() -> dailyLimitedConnectedUserWorkflowFacade.build(connectedUserRun,
            CONNECTED_USER_WORKFLOW_TARGET, PROMPT))
                .hasMessage("Generation failed");
    }

    @Test
    void testBuildRefusesBlankPrompt() {
        assertThatThrownBy(
            () -> connectedUserWorkflowFacade.build(connectedUserRun, CONNECTED_USER_WORKFLOW_TARGET, " "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private ConnectedUserWorkflowFacade createConnectedUserWorkflowFacade(int maxConcurrentGenerations) {
        return createConnectedUserWorkflowFacade(maxConcurrentGenerations, 0);
    }

    private ConnectedUserWorkflowFacade
        createConnectedUserWorkflowFacade(int maxConcurrentGenerations, int maxGenerationsPerDay) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        ApplicationProperties.Embedded.ConnectedUserWorkflow connectedUserWorkflowProperties =
            embedded.getConnectedUserWorkflow();

        connectedUserWorkflowProperties.setMaxConcurrentGenerations(maxConcurrentGenerations);
        connectedUserWorkflowProperties.setMaxGenerationsPerUserPerDay(maxGenerationsPerDay);

        return new ConnectedUserWorkflowFacadeImpl(
            applicationProperties, connectedUserWorkflowDetailsResolver, mock(ConfirmationTokenService.class),
            connectedUserProjectFacade, connectedUserProjectService, mock(ConnectedUserProjectWorkflowService.class),
            mock(ConnectedUserWorkflowConnectionResolver.class), platformTransactionManager,
            mock(ProjectDeploymentService.class), mock(ProjectDeploymentWorkflowService.class),
            projectWorkflowService, mock(WorkflowComponentResolver.class), workflowService, clock);
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Instant instant() {
            return instant;
        }

        @Override
        public Clock withZone(ZoneId zoneId) {
            return this;
        }

        private void setInstant(Instant instant) {
            this.instant = instant;
        }
    }
}
