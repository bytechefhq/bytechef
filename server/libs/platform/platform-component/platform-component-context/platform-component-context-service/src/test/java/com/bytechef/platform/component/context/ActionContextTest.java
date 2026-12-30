/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.component.context;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.log.EditorLogFileStorage;
import com.bytechef.platform.component.log.LogFileStorage;
import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.component.task.TaskKey;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import io.micrometer.tracing.Tracer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
class ActionContextTest {

    private final ApplicationEventPublisher applicationEventPublisher = mock(ApplicationEventPublisher.class);

    @Test
    void testGetApprovalLinksSignsTheTokenUntilTheApprovalExpires() {
        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.toSignedTokenIfConfigured(anyString(), any(Duration.class)))
            .thenReturn(Optional.of("signed-token"));

        ActionContextImpl actionContext = createActionContext(approvalTokens);

        Instant now = Instant.now();

        Instant expiresAt = now.plus(Duration.ofDays(45));

        ApprovalLinks approvalLinks = actionContext.getApprovalLinks(expiresAt);

        assertNotNull(approvalLinks);
        assertEquals("signed-token", approvalLinks.resumeId());
        assertEquals("https://example.com/job/resume/signed-token", approvalLinks.resumeUrl());
        assertEquals("https://example.com/resume/signed-token", approvalLinks.formUrl());

        ArgumentCaptor<Duration> ttlArgumentCaptor = ArgumentCaptor.forClass(Duration.class);

        verify(approvalTokens).toSignedTokenIfConfigured(
            eq(actionContext.getJobResumeId()), ttlArgumentCaptor.capture());

        Duration ttl = ttlArgumentCaptor.getValue();

        assertTrue(ttl.compareTo(Duration.ofDays(45)) > 0);
        assertTrue(ttl.compareTo(Duration.ofDays(46)) < 0);
    }

    @Test
    void testActionOfAClusterElementWithoutRunControlKeepsTheFactsButHasNoControl() {
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

        ContextFactory contextFactory = createContextFactory(eventPublisher, "https://example.com");

        ActionContextAware actionContext = (ActionContextAware) contextFactory.createActionContext(
            "aiAgent", 1, "chat", 5L, 6L, 200L, 10L, "workflow1", null, 2L, PlatformType.AUTOMATION, true, true,
            null);

        ClusterElementContextAware clusterElementContext =
            (ClusterElementContextAware) actionContext.toClusterElementContext("script", 1, "javaScript", null);

        ClusterElementContextAware clusterElementContextWithoutRunControl = clusterElementContext.withoutRunControl();

        ClusterElementContextAware nestedClusterElementContext =
            (ClusterElementContextAware) clusterElementContextWithoutRunControl.toClusterElementContext(
                "aiAgent", 1, "aiAgent", null);

        ActionContextAware calledActionContext =
            (ActionContextAware) clusterElementContextWithoutRunControl.toActionContext("wait", 1, "pause", null);

        List<ActionContextAware> calledActionContexts = List.of(
            calledActionContext,
            (ActionContextAware) calledActionContext.toActionContext("wait", 1, "pause", null),
            calledActionContext.withoutTestRunPause(),
            (ActionContextAware) nestedClusterElementContext.toActionContext("wait", 1, "pause", null));

        for (ActionContextAware context : calledActionContexts) {
            assertEquals(5L, context.getJobPrincipalId());
            assertEquals(6L, context.getJobPrincipalWorkflowId());
            assertEquals(200L, context.getJobId());
            assertEquals(10L, context.getTaskExecutionId());
            assertEquals("workflow1", context.getWorkflowId());
            assertEquals(2L, context.getEnvironmentId());
            assertEquals(PlatformType.AUTOMATION, context.getPlatformType());
            assertTrue(context.isEditorEnvironment());

            IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> context.suspend(new ActionContext.Suspend(Map.of(), null)));

            assertEquals(
                "An action that a script or a nested agent calls cannot pause the run, so it cannot wait for an " +
                    "approval, an answer or a point in time. Use a workflow step for it instead.",
                exception.getMessage());
            assertThrows(IllegalStateException.class, context::checkRunControl);
            assertThrows(
                IllegalStateException.class, () -> context.approval(ActionContext.Approval::generateLinks));
            assertFalse(context.isPausableTestRun());
            assertNull(context.getApprovalLinks(Instant.now()));
            assertNull(context.getResumeUrl());
            assertNull(context.getSuspend());

            context.event(event -> event.publishActionProgressEvent(50));
        }

        verifyNoInteractions(eventPublisher);

        assertNull(actionContext.getSuspend());
        assertNotNull(actionContext.getResumeUrl());
        assertDoesNotThrow(actionContext::checkRunControl);
        assertSame(
            clusterElementContextWithoutRunControl, clusterElementContextWithoutRunControl.withoutRunControl());
    }

    @Test
    void testContextWithoutRunControlHasNoControlWithoutTestRunPauseEither() {
        ActionContextImpl pausableActionContext = ActionContextImpl.builder(
            "aiAgent", 1, "chat", true, mock(CacheManager.class), mock(DataStorage.class),
            mock(ApplicationEventPublisher.class), mock(HttpClientExecutor.class), mock(TempFileStorage.class), null)
            .jobId(200L)
            .pausableTestRun(true)
            .runControlDisabled(true)
            .build();

        ActionContextAware actionContext = pausableActionContext.withoutTestRunPause();

        assertThrows(
            IllegalStateException.class, () -> actionContext.suspend(new ActionContext.Suspend(Map.of(), null)));
    }

    @Test
    void testActionCalledFromAnActionCannotSuspendTheRun() {
        ActionContextAware actionContext = createActionContext();

        ActionContextAware calledActionContext =
            (ActionContextAware) actionContext.toActionContext("wait", 1, "pause", null);

        calledActionContext.suspend(new ActionContext.Suspend(Map.of(), null));

        assertNull(actionContext.getSuspend());
    }

    @Test
    void testGetApprovalLinksShortensTheSignedResumeId() {
        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.toSignedTokenIfConfigured(anyString(), any(Duration.class)))
            .thenReturn(Optional.of("signed-token"));
        when(approvalTokens.toShortToken("signed-token")).thenReturn(Optional.of("short-id"));

        ActionContextImpl actionContext = createActionContext(approvalTokens);

        ApprovalLinks approvalLinks = actionContext.getApprovalLinks(Instant.now());

        assertNotNull(approvalLinks);
        assertEquals("short-id", approvalLinks.shortResumeId());
    }

    @Test
    void testGetApprovalLinksHasNoShortResumeIdWhenTheResumeIdCannotBeShortened() {
        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.toSignedTokenIfConfigured(anyString(), any(Duration.class)))
            .thenReturn(Optional.of("signed-token"));
        when(approvalTokens.toShortToken("signed-token")).thenReturn(Optional.empty());

        ActionContextImpl actionContext = createActionContext(approvalTokens);

        ApprovalLinks approvalLinks = actionContext.getApprovalLinks(Instant.now());

        assertNotNull(approvalLinks);
        assertNull(approvalLinks.shortResumeId());
    }

    @Test
    void testGetApprovalLinksHasNoShortResumeIdWithoutApprovalTokens() {
        ActionContextImpl actionContext = createActionContext();

        ApprovalLinks approvalLinks = actionContext.getApprovalLinks(Instant.now());

        assertNotNull(approvalLinks);
        assertNull(approvalLinks.shortResumeId());
    }

    @Test
    void testGetApprovalLinksIsNullWithoutAPublicUrl() {
        ActionContextImpl actionContext = ActionContextImpl.builder(
            "approval", 1, "requestApproval", false, mock(CacheManager.class), mock(DataStorage.class),
            mock(ApplicationEventPublisher.class), mock(HttpClientExecutor.class), mock(TempFileStorage.class), null)
            .jobId(200L)
            .build();

        assertNull(actionContext.getApprovalLinks(Instant.now()));
    }

    @Test
    void testPausableTestRunFlagAndTaskKeyReachTheActionContext() {
        ContextFactory contextFactory = createContextFactory();

        ActionContext actionContext = contextFactory.createActionContext(
            "approval", 1, "requestApproval", null, null, 200L, 10L, "workflow1", null, null, null, true, true,
            new TaskKey("null/-1/approval_1"));

        assertTrue(((ActionContextAware) actionContext).isPausableTestRun());
        assertEquals("null/-1/approval_1", ((ActionContextAware) actionContext).getTaskKey());
    }

    @Test
    void testAnAgentOfASpringAgentToolSeesThePausableTestRun() {
        ContextFactory contextFactory = createContextFactory();

        ActionContextAware actionContext = (ActionContextAware) contextFactory.createActionContext(
            "aiAgent", 1, "chat", null, null, 200L, 10L, "workflow1", null, null, null, true, true, null);

        ClusterElementContextAware clusterElementContext =
            (ClusterElementContextAware) actionContext.toClusterElementContext("springAgent", 1, "springAgent", null);

        ActionContextAware toolContext = (ActionContextAware) clusterElementContext.toActionContext(
            "springAgent", 1, "springAgent", null);

        assertTrue(
            toolContext.createMemberContext(() -> true)
                .isPausableTestRun());
    }

    @Test
    void testOnlyTheDataOfAnEarlierJobCanBeRead() {
        DataStorage dataStorage = mock(DataStorage.class);

        when(
            dataStorage.fetch(
                eq("springAgent"), eq(DataStorageScope.CURRENT_EXECUTION), anyString(), eq("key"), eq(2L),
                eq(PlatformType.AUTOMATION)))
                    .thenAnswer(invocation -> Optional.of("value of job " + invocation.getArgument(2)));

        ContextFactory contextFactory = createContextFactory(dataStorage);

        TaskKey taskKey = new TaskKey("path:0:springAgent_1", List.of(150L, 100L));

        ActionContextAware actionContext = (ActionContextAware) contextFactory.createActionContext(
            "springAgent", 1, "run", null, null, 200L, 10L, "workflow1", null, 2L, PlatformType.AUTOMATION, false,
            false, taskKey);

        assertEquals(List.of(150L, 100L), actionContext.getEarlierJobIds());
        assertEquals(Optional.of("value of job 100"), actionContext.fetchEarlierJobData(100L, "key"));
        assertEquals(Optional.empty(), actionContext.fetchEarlierJobData(120L, "key"));

        ActionContextAware editorActionContext = (ActionContextAware) contextFactory.createActionContext(
            "springAgent", 1, "run", null, null, 200L, 10L, "workflow1", null, 2L, PlatformType.AUTOMATION, true,
            false, taskKey);

        assertEquals(Optional.empty(), editorActionContext.fetchEarlierJobData(100L, "key"));
    }

    @Test
    void testFlagDefaultsToFalse() {
        ContextFactory contextFactory = createContextFactory();

        ActionContext actionContext = contextFactory.createActionContext(
            "approval", 1, "requestApproval", null, null, 200L, 10L, "workflow1", null, null, null, true);

        assertFalse(((ActionContextAware) actionContext).isPausableTestRun());
    }

    @Test
    void testClusterElementActionContextSeesTheRootFlag() {
        ContextFactory contextFactory = createContextFactory();

        ActionContextAware actionContext = (ActionContextAware) contextFactory.createActionContext(
            "aiAgent", 1, "chat", null, null, 200L, 10L, "workflow1", null, null, null, true, true, null);

        ClusterElementContextAware clusterElementContext =
            (ClusterElementContextAware) actionContext.toClusterElementContext("approval", 1, "requestApproval", null);

        ActionContext clusterElementActionContext = clusterElementContext.toActionContext(
            "approval", 1, "requestApproval", null);

        assertTrue(((ActionContextAware) clusterElementActionContext).isPausableTestRun());
    }

    @Test
    void testContextWithoutTestRunPauseKeepsItsToolsFromPausing() {
        ContextFactory contextFactory = createContextFactory();

        ActionContextAware actionContext = (ActionContextAware) contextFactory.createActionContext(
            "aiAgent", 1, "chat", null, null, 200L, 10L, "workflow1", null, null, null, true, true, null);

        ActionContextAware nonPausingActionContext = actionContext.withoutTestRunPause();

        ClusterElementContextAware clusterElementContext =
            (ClusterElementContextAware) nonPausingActionContext.toClusterElementContext(
                "workflow", 1, "callWorkflow", null);

        ActionContextAware clusterElementActionContext = (ActionContextAware) clusterElementContext.toActionContext(
            "workflow", 1, "callWorkflow", null);

        assertFalse(nonPausingActionContext.isPausableTestRun());
        assertFalse(clusterElementActionContext.isPausableTestRun());
        assertEquals(200L, clusterElementActionContext.getJobId());
        assertEquals("workflow1", clusterElementActionContext.getWorkflowId());
        assertTrue(actionContext.isPausableTestRun());
    }

    @Test
    void testContextWithoutTestRunPauseSuspendsTheOriginalContext() {
        ContextFactory contextFactory = createContextFactory();

        ActionContextAware actionContext = (ActionContextAware) contextFactory.createActionContext(
            "aiAgent", 1, "chat", null, null, 200L, 10L, "workflow1", null, null, null, true, true, null);

        ActionContext.Suspend suspend = new ActionContext.Suspend(Map.of(), null);

        ActionContextAware nonPausingActionContext = actionContext.withoutTestRunPause();

        nonPausingActionContext.suspend(suspend);

        assertEquals(suspend, actionContext.getSuspend());
    }

    @Test
    void testContextThatCannotPauseIsReturnedAsIs() {
        ActionContextImpl actionContext = createActionContext();

        assertSame(actionContext, actionContext.withoutTestRunPause());
    }

    @Test
    void testContextWithoutRunControlKeepsTheFactsOfTheRun() {
        ActionContextAware actionContext = createRunContext();

        for (ActionContextAware contextWithoutRunControl : createContextsWithoutRunControl(actionContext)) {
            assertEquals(5L, contextWithoutRunControl.getJobPrincipalId());
            assertEquals(6L, contextWithoutRunControl.getJobPrincipalWorkflowId());
            assertEquals(200L, contextWithoutRunControl.getJobId());
            assertEquals(10L, contextWithoutRunControl.getTaskExecutionId());
            assertEquals("workflow1", contextWithoutRunControl.getWorkflowId());
            assertEquals(2L, contextWithoutRunControl.getEnvironmentId());
            assertEquals(PlatformType.AUTOMATION, contextWithoutRunControl.getPlatformType());
            assertTrue(contextWithoutRunControl.isEditorEnvironment());
        }
    }

    @Test
    void testContextWithoutRunControlCannotPauseTheRun() {
        ActionContextAware actionContext = createRunContext();

        ActionContext.Suspend suspend = new ActionContext.Suspend(Map.of(), null);

        for (ActionContextAware contextWithoutRunControl : createContextsWithoutRunControl(actionContext)) {
            IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> contextWithoutRunControl.suspend(suspend));

            assertEquals(
                "An action that a script or a nested agent calls cannot pause the run, so it cannot wait for an " +
                    "approval, an answer or a point in time. Use a workflow step for it instead.",
                exception.getMessage());
            assertNull(contextWithoutRunControl.getSuspend());
            assertNull(actionContext.getSuspend());
        }

        actionContext.suspend(suspend);

        for (ActionContextAware contextWithoutRunControl : createContextsWithoutRunControl(actionContext)) {
            assertNull(contextWithoutRunControl.getSuspend());
        }
    }

    @Test
    void testACopyOfAContextWithoutRunControlHasTheSameLimits() {
        ActionContextAware contextWithoutRunControl = ActionContextImpl.builder(
            "aiAgent", 1, "chat", true, mock(CacheManager.class), mock(DataStorage.class), applicationEventPublisher,
            mock(HttpClientExecutor.class), mock(TempFileStorage.class), null)
            .jobId(200L)
            .pausableTestRun(true)
            .runControlDisabled(true)
            .tracer(mock(Tracer.class))
            .build();

        ActionContextAware copiedContext = contextWithoutRunControl.withoutTestRunPause();

        copiedContext.event(event -> event.publishActionProgressEvent(50));

        assertNotSame(contextWithoutRunControl, copiedContext);
        assertThrows(
            IllegalStateException.class, () -> copiedContext.suspend(new ActionContext.Suspend(Map.of(), null)));
        verifyNoInteractions(applicationEventPublisher);
    }

    @Test
    void testContextWithoutRunControlHasNoLinksAndPublishesNoEvents() {
        ActionContextAware actionContext = createRunContext();

        for (ActionContextAware contextWithoutRunControl : createContextsWithoutRunControl(actionContext)) {
            contextWithoutRunControl.event(event -> event.publishActionProgressEvent(50));

            assertFalse(contextWithoutRunControl.isPausableTestRun());
            assertNull(contextWithoutRunControl.getApprovalLinks(Instant.now()));
            assertNull(contextWithoutRunControl.getResumeUrl());
            assertNull(contextWithoutRunControl.getJobResumeId());
            assertThrows(
                IllegalStateException.class,
                () -> contextWithoutRunControl.approval(ActionContext.Approval::generateLinks));
        }

        verifyNoInteractions(applicationEventPublisher);
        assertNull(actionContext.getJobResumeId());
        assertTrue(actionContext.isPausableTestRun());
        assertNotNull(actionContext.getResumeUrl());
    }

    private static List<ActionContextAware> createContextsWithoutRunControl(ActionContextAware actionContext) {
        ActionContextAware contextWithoutRunControl = actionContext.withoutRunControl();

        ClusterElementContextAware clusterElementContext =
            (ClusterElementContextAware) contextWithoutRunControl.toClusterElementContext("aiAgent", 1, "aiAgent",
                null);
        ClusterElementContextAware nestedClusterElementContext =
            (ClusterElementContextAware) clusterElementContext.toClusterElementContext("slack", 1, "send", null);

        return List.of(
            contextWithoutRunControl,
            (ActionContextAware) contextWithoutRunControl.toActionContext("wait", 1, "pause", null),
            (ActionContextAware) clusterElementContext.toActionContext("wait", 1, "pause", null),
            (ActionContextAware) nestedClusterElementContext.toActionContext("wait", 1, "pause", null),
            contextWithoutRunControl.withoutTestRunPause(),
            contextWithoutRunControl.withoutRunControl());
    }

    private ActionContextAware createRunContext() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setPublicUrl("https://example.com");

        @SuppressWarnings("unchecked")
        ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

        ContextFactory contextFactory = new ContextFactoryImpl(
            mock(ApplicationContext.class), applicationProperties, mock(CacheManager.class), mock(DataStorage.class),
            mock(EditorLogFileStorage.class), mock(EditorTempFileStorage.class), applicationEventPublisher,
            approvalTokensProvider, mock(LogFileStorage.class), mock(TempFileStorage.class), mock(Tracer.class),
            mock(TriggerLogFileStorage.class));

        return (ActionContextAware) contextFactory.createActionContext(
            "aiAgent", 1, "chat", 5L, 6L, 200L, 10L, "workflow1", null, 2L, PlatformType.AUTOMATION, true, true,
            null);
    }

    @Test
    void testAMemberContextKeepsItsOwnSuspend() {
        ActionContextImpl actionContext = createActionContext();

        ActionContextAware memberContext = actionContext.createMemberContext(() -> true);
        ActionContextAware otherMemberContext = actionContext.createMemberContext(() -> false);

        assertEquals(actionContext.getJobId(), memberContext.getJobId());
        assertFalse(memberContext.mustDeferSuspend());

        memberContext.suspend(new ActionContext.Suspend(Map.of("key", "value"), null));

        assertNotNull(memberContext.getSuspend());
        assertNull(actionContext.getSuspend());
        assertNull(otherMemberContext.getSuspend());
        assertFalse(memberContext.isSuspendDeferred());
        assertFalse(otherMemberContext.isSuspendDeferred());
        assertTrue(otherMemberContext.mustDeferSuspend());
        assertTrue(otherMemberContext.isSuspendDeferred());
        assertFalse(actionContext.mustDeferSuspend());
    }

    private static ContextFactory createContextFactory() {
        return createContextFactory(mock(DataStorage.class));
    }

    private static ContextFactory createContextFactory(DataStorage dataStorage) {
        @SuppressWarnings("unchecked")
        ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

        return new ContextFactoryImpl(
            mock(ApplicationContext.class), new ApplicationProperties(), mock(CacheManager.class),
            dataStorage, mock(EditorLogFileStorage.class), mock(EditorTempFileStorage.class),
            mock(ApplicationEventPublisher.class), approvalTokensProvider, mock(LogFileStorage.class),
            mock(TempFileStorage.class), mock(Tracer.class), mock(TriggerLogFileStorage.class));
    }

    private static ActionContextImpl createActionContext() {
        return createActionContext(null);
    }

    private static ActionContextImpl createActionContext(@Nullable ApprovalTokens approvalTokens) {
        return ActionContextImpl.builder(
            "approval", 1, "requestApproval", false, mock(CacheManager.class), mock(DataStorage.class),
            mock(ApplicationEventPublisher.class), mock(HttpClientExecutor.class), mock(TempFileStorage.class),
            approvalTokens)
            .jobId(200L)
            .publicUrl("https://example.com")
            .build();
    }

    private static ContextFactory createContextFactory(ApplicationEventPublisher eventPublisher, String publicUrl) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setPublicUrl(publicUrl);

        @SuppressWarnings("unchecked")
        ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

        return new ContextFactoryImpl(
            mock(ApplicationContext.class), applicationProperties, mock(CacheManager.class), mock(DataStorage.class),
            mock(EditorLogFileStorage.class), mock(EditorTempFileStorage.class), eventPublisher,
            approvalTokensProvider, mock(LogFileStorage.class), mock(TempFileStorage.class), mock(Tracer.class),
            mock(TriggerLogFileStorage.class));
    }
}
