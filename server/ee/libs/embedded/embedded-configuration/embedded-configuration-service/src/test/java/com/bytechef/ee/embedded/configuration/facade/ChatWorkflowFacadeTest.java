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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.exception.ChatWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowDetailsResolver;
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowTarget;
import com.bytechef.ee.embedded.configuration.hostapp.ConfirmationTokenService;
import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ChatWorkflowFacadeTest {

    private static final ChatWorkflowTarget CHAT_WORKFLOW_TARGET = new ChatWorkflowTarget(
        "chat-1", "https://example.com/chat", "secret", "crewline/v1/postMessage");
    private static final String PROMPT = "Post new leads to Slack";
    private static final long TIMEOUT_SECONDS = 10;

    private final ConnectedUserProjectFacade connectedUserProjectFacade = mock(ConnectedUserProjectFacade.class);
    private final ConnectedUserProjectService connectedUserProjectService = mock(ConnectedUserProjectService.class);
    private final PlatformTransactionManager platformTransactionManager = mock(PlatformTransactionManager.class);

    private ChatWorkflowFacade chatWorkflowFacade;
    private ConnectedUserRun connectedUserRun;

    @BeforeEach
    void beforeEach() {
        chatWorkflowFacade = createChatWorkflowFacade(1);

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
            () -> chatWorkflowFacade.build(connectedUserRun, CHAT_WORKFLOW_TARGET, PROMPT));

        assertThat(startedLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        ConnectedUserRun otherConnectedUserRun = new ConnectedUserRun(
            43L, "user-2", Environment.PRODUCTION, "agent-uuid");

        assertThatThrownBy(() -> chatWorkflowFacade.build(otherConnectedUserRun, CHAT_WORKFLOW_TARGET, PROMPT))
            .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                assertThat(configurationException.getErrorKey())
                    .isEqualTo(ChatWorkflowErrorType.LIMIT_REACHED.getErrorKey());
                assertThat(configurationException.getMessage())
                    .isEqualTo("Too many workflows are being built right now. Try again in a minute.");
            });

        releaseLatch.countDown();

        assertThatThrownBy(() -> firstBuildFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            .hasRootCauseMessage("Generation failed");

        assertThatThrownBy(() -> chatWorkflowFacade.build(connectedUserRun, CHAT_WORKFLOW_TARGET, PROMPT))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Generation failed");

        verify(connectedUserProjectFacade, times(2)).createProjectWorkflow(
            anyString(), anyString(), anyString(), any(), anyBoolean());
    }

    @Test
    void testSecondChangeOfTheSameUserIsRefusedWhileOneRuns() throws Exception {
        ChatWorkflowFacade twoGenerationsChatWorkflowFacade = createChatWorkflowFacade(2);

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
            () -> twoGenerationsChatWorkflowFacade.build(connectedUserRun, CHAT_WORKFLOW_TARGET, PROMPT));

        assertThat(startedLatch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(
            () -> twoGenerationsChatWorkflowFacade.update(
                connectedUserRun, CHAT_WORKFLOW_TARGET, "workflow-uuid", "Make it Monday"))
                    .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> {
                        assertThat(configurationException.getErrorKey())
                            .isEqualTo(ChatWorkflowErrorType.LIMIT_REACHED.getErrorKey());
                        assertThat(configurationException.getMessage())
                            .isEqualTo("Another workflow change is still running. Try again in a minute.");
                    });

        ConnectedUserRun otherConnectedUserRun = new ConnectedUserRun(
            43L, "user-2", Environment.PRODUCTION, "agent-uuid");

        releaseLatch.countDown();

        assertThatThrownBy(() -> firstBuildFuture.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            .hasRootCauseMessage("Generation failed");

        assertThatThrownBy(
            () -> twoGenerationsChatWorkflowFacade.build(otherConnectedUserRun, CHAT_WORKFLOW_TARGET, PROMPT))
                .hasMessage("Generation failed");
    }

    @Test
    void testEnableLocksTheUserInsideItsTransaction() {
        assertThatThrownBy(
            () -> chatWorkflowFacade.enable(connectedUserRun, CHAT_WORKFLOW_TARGET, "workflow-uuid", "token"))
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
    void testBuildRefusesBlankPrompt() {
        assertThatThrownBy(() -> chatWorkflowFacade.build(connectedUserRun, CHAT_WORKFLOW_TARGET, " "))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private ChatWorkflowFacade createChatWorkflowFacade(int maxConcurrentGenerations) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        ApplicationProperties.Embedded.ChatWorkflow chatWorkflowProperties = embedded.getChatWorkflow();

        chatWorkflowProperties.setMaxConcurrentGenerations(maxConcurrentGenerations);

        return new ChatWorkflowFacadeImpl(
            applicationProperties, mock(ChatWorkflowDetailsResolver.class), mock(ConfirmationTokenService.class),
            connectedUserProjectFacade, connectedUserProjectService,
            mock(ConnectedUserWorkflowConnectionResolver.class), platformTransactionManager,
            mock(ProjectDeploymentService.class), mock(ProjectDeploymentWorkflowService.class),
            mock(ProjectWorkflowService.class), mock(WorkflowComponentResolver.class), mock(WorkflowService.class));
    }
}
