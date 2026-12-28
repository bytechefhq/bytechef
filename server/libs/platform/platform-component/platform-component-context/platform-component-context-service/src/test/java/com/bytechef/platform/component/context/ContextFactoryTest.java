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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Approval;
import com.bytechef.component.definition.ActionContext.Approval.Links;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ActionContextAware.ApprovalLinks;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.LogEntryBufferAware;
import com.bytechef.platform.component.definition.TriggerContextAware;
import com.bytechef.platform.component.definition.datastream.ClusterElementResolverFunction;
import com.bytechef.platform.component.log.EditorLogFileStorage;
import com.bytechef.platform.component.log.LogFileStorage;
import com.bytechef.platform.component.log.TriggerLogFileStorage;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import io.micrometer.tracing.Tracer;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;

/**
 * @author Ivica Cardic
 */
class ContextFactoryTest {

    private final EditorLogFileStorage editorLogFileStorage = mock(EditorLogFileStorage.class);
    private final LogFileStorage logFileStorage = mock(LogFileStorage.class);
    private final TriggerLogFileStorage triggerLogFileStorage = mock(TriggerLogFileStorage.class);

    private ContextFactory contextFactory;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        @SuppressWarnings("unchecked")
        ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

        contextFactory = new ContextFactoryImpl(
            mock(ApplicationContext.class), applicationProperties, mock(CacheManager.class), mock(DataStorage.class),
            editorLogFileStorage, mock(EditorTempFileStorage.class), mock(ApplicationEventPublisher.class),
            approvalTokensProvider, logFileStorage, mock(TempFileStorage.class), mock(Tracer.class),
            triggerLogFileStorage);
    }

    @Test
    void testATriggerRunningForAnExecutionLogsToTheTriggerStoreUnderThatExecutionOnceFlushed() {
        TriggerContext triggerContext = contextFactory.createTriggerContext(
            "webhook", 1, "newRequest", null, "workflow-uuid", null, null, PlatformType.AUTOMATION, false, 77L);

        triggerContext.log(log -> log.info("request received"));

        verify(triggerLogFileStorage, never()).storeLogEntries(anyLong(), anyLong(), anyList());

        ((LogEntryBufferAware) triggerContext).flushLogEntries();

        verify(triggerLogFileStorage).storeLogEntries(eq(77L), eq(77L), anyList());
        verify(triggerLogFileStorage).awaitPendingWrites(77L, 77L);
        verify(logFileStorage, never()).storeLogEntries(anyLong(), anyLong(), anyList());
        verify(editorLogFileStorage, never()).storeLogEntries(anyLong(), anyLong(), anyList());
    }

    @Test
    void testAnEditorTriggerContextCarriesTheWorkflowId() {
        TriggerContext triggerContext = contextFactory.createTriggerContext(
            "dataTable", 1, "recordCreated", null, null, "workflow-1", null, null, null, true);

        assertThat(((TriggerContextAware) triggerContext).getWorkflowId()).isEqualTo("workflow-1");
    }

    @Test
    void testAnEditorClusterElementContextCarriesTheWorkflowId() {
        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            "knowledgeBase", 1, "search", null, "workflow-1", true, null);

        ActionContext actionContext = ((ClusterElementContextAware) clusterElementContext).toActionContext(
            "knowledgeBase", 1, "search", null);

        assertThat(((ActionContextAware) actionContext).getWorkflowId()).isEqualTo("workflow-1");
    }

    @Test
    void testATriggerContextWithoutAWorkflowIdReturnsNull() {
        TriggerContext triggerContext = contextFactory.createTriggerContext(
            "webhook", 1, "newRequest", null, "workflow-uuid", null, null, PlatformType.AUTOMATION, true);

        assertThat(((TriggerContextAware) triggerContext).getWorkflowId()).isNull();
    }

    @Test
    void testATriggerWithoutAnExecutionLogsNowhere() {
        TriggerContext triggerContext = contextFactory.createTriggerContext(
            "webhook", 1, "newRequest", null, "workflow-uuid", null, null, PlatformType.AUTOMATION, true);

        triggerContext.log(log -> log.info("test output"));

        verify(triggerLogFileStorage, never()).storeLogEntries(anyLong(), anyLong(), anyList());
        verify(logFileStorage, never()).storeLogEntries(anyLong(), anyLong(), anyList());
        verify(editorLogFileStorage, never()).storeLogEntries(anyLong(), anyLong(), anyList());
    }

    @Test
    void testAnActionStillLogsToTheJobStoreOfItsEnvironment() {
        ActionContext productionContext = contextFactory.createActionContext(
            "httpClient", 1, "get", null, null, 1L, 10L, "workflowId", null, null, PlatformType.AUTOMATION, false);
        ActionContext editorContext = contextFactory.createActionContext(
            "httpClient", 1, "get", null, null, 2L, 20L, "workflowId", null, null, PlatformType.AUTOMATION, true);

        productionContext.log(log -> log.warn("production"));
        editorContext.log(log -> log.warn("editor"));

        verify(logFileStorage).storeLogEntries(eq(1L), eq(10L), anyList());
        verify(editorLogFileStorage).storeLogEntries(eq(2L), eq(20L), anyList());
        verify(triggerLogFileStorage, never()).storeLogEntries(anyLong(), anyLong(), any());
    }

    @Test
    void testAnActionContextCarriesTheIdempotencyKeyAndThePausableTestRunFlag() {
        ActionContext actionContext = contextFactory.createActionContext(
            "httpClient", 1, "post", null, null, 1L, 10L, "workflowId", null, null, PlatformType.AUTOMATION, true, true,
            "step-key");

        assertThat(actionContext.getIdempotencyKey()).isEqualTo("step-key");
        assertThat(((ActionContextAware) actionContext).isPausableTestRun()).isTrue();
    }

    @Test
    void testNarrowerCreateActionContextOverloadsGiveARandomIdempotencyKey() {
        ActionContext actionContext = contextFactory.createActionContext(
            "httpClient", 1, "post", null, null, 1L, 10L, "workflowId", null, null, PlatformType.AUTOMATION, true);
        ActionContext pausableActionContext = contextFactory.createActionContext(
            "httpClient", 1, "post", null, null, 1L, 10L, "workflowId", null, null, PlatformType.AUTOMATION, true,
            true);

        assertThat(actionContext.getIdempotencyKey()).matches("[0-9a-f]{32}");
        assertThat(pausableActionContext.getIdempotencyKey()).matches("[0-9a-f]{32}")
            .isNotEqualTo(actionContext.getIdempotencyKey());
        assertThat(((ActionContextAware) actionContext).isPausableTestRun()).isFalse();
        assertThat(((ActionContextAware) pausableActionContext).isPausableTestRun()).isTrue();
    }

    @Test
    void testAToolCallContextReadsComponentDataInItsEnvironment() {
        DataStorage dataStorage = mock(DataStorage.class);

        @SuppressWarnings("unchecked")
        ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

        ContextFactory toolContextFactory = new ContextFactoryImpl(
            mock(ApplicationContext.class), new ApplicationProperties(), mock(CacheManager.class), dataStorage,
            editorLogFileStorage, mock(EditorTempFileStorage.class), mock(ApplicationEventPublisher.class),
            approvalTokensProvider, logFileStorage, mock(TempFileStorage.class), mock(Tracer.class),
            triggerLogFileStorage);

        ClusterElementContext clusterElementContext = toolContextFactory.createClusterElementContext(
            "whatsApp", 1, "sendMessage", null, 5L, PlatformType.AUTOMATION, false);

        ActionContext actionContext = ((ClusterElementContextAware) clusterElementContext).toActionContext(
            "whatsApp", 1, "sendMessage", null);

        actionContext.data(data -> data.fetch(ActionContext.Data.Scope.ACCOUNT, "conversation"));

        verify(dataStorage).fetch(
            eq("whatsApp"), eq(DataStorageScope.ACCOUNT), eq(""), eq("conversation"), eq(5L),
            eq(PlatformType.AUTOMATION));
    }

    @Test
    void testAnOptionsContextCarriesTheWorkflowIdOfTheEditedWorkflow() {
        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            "workflow", 1, "callAiAgent", null, "workflowId", true, mock(ClusterElementResolverFunction.class));

        assertThat(((ClusterElementContextAware) clusterElementContext).getWorkflowId()).isEqualTo("workflowId");
    }

    @Test
    void testAClusterElementContextWithoutAWorkflowHasNoWorkflowId() {
        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            "workflow", 1, "callAiAgent", null, true);

        assertThat(((ClusterElementContextAware) clusterElementContext).getWorkflowId()).isNull();
    }

    @Test
    void testApprovalLinksCarryAShortResumeId() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setPublicUrl("https://example.com");

        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

        when(approvalTokens.toSignedTokenIfConfigured(anyString(), any(Duration.class)))
            .thenReturn(Optional.of("signed-token"));
        when(approvalTokens.toShortToken("signed-token")).thenReturn(Optional.of("short-id"));

        @SuppressWarnings("unchecked")
        ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

        when(approvalTokensProvider.getIfAvailable()).thenReturn(approvalTokens);

        ContextFactory mintingContextFactory = new ContextFactoryImpl(
            mock(ApplicationContext.class), applicationProperties, mock(CacheManager.class), mock(DataStorage.class),
            editorLogFileStorage, mock(EditorTempFileStorage.class), mock(ApplicationEventPublisher.class),
            approvalTokensProvider, logFileStorage, mock(TempFileStorage.class), mock(Tracer.class),
            triggerLogFileStorage);

        ActionContext actionContext = mintingContextFactory.createActionContext(
            "approval", 1, "requestApproval", null, null, 1L, 10L, "workflowId", null, null, PlatformType.AUTOMATION,
            false);

        ApprovalLinks approvalLinks = ((ActionContextAware) actionContext).getApprovalLinks(Instant.now());

        assertThat(approvalLinks).isNotNull();
        assertThat(approvalLinks.shortResumeId()).isEqualTo("short-id");
    }

    @Nested
    @SuppressWarnings("deprecation")
    class ClusterElementApprovalLinksTest {

        @Test
        void testAClusterElementOfAnActionSignsApprovalLinksWithTheConfiguredApprovalTokens() {
            ApplicationProperties applicationProperties = new ApplicationProperties();

            applicationProperties.setPublicUrl("https://example.com");

            ApprovalTokens approvalTokens = mock(ApprovalTokens.class);

            when(approvalTokens.toSignedTokenIfConfigured(anyString())).thenReturn(Optional.of("signed-token"));

            @SuppressWarnings("unchecked")
            ObjectProvider<ApprovalTokens> approvalTokensProvider = mock(ObjectProvider.class);

            when(approvalTokensProvider.getIfAvailable()).thenReturn(approvalTokens);

            ContextFactory signingContextFactory = new ContextFactoryImpl(
                mock(ApplicationContext.class), applicationProperties, mock(CacheManager.class),
                mock(DataStorage.class), editorLogFileStorage, mock(EditorTempFileStorage.class),
                mock(ApplicationEventPublisher.class), approvalTokensProvider, logFileStorage,
                mock(TempFileStorage.class), mock(Tracer.class), triggerLogFileStorage);

            ActionContext actionContext = signingContextFactory.createActionContext(
                "aiAgent", 1, "chat", null, null, 1L, 10L, "workflowId", null, null, PlatformType.AUTOMATION, false);

            ClusterElementContext clusterElementContext = ((ActionContextAware) actionContext).toClusterElementContext(
                "approvalTool", 1, "approvalElement", null);

            ActionContext toolActionContext = ((ClusterElementContextAware) clusterElementContext).toActionContext(
                "approval", 1, "requestApproval", null);

            Links links = toolActionContext.approval(Approval::generateLinks);

            assertThat(links.approvalLink()).isEqualTo("https://example.com/approvals/signed-token");
            assertThat(links.disapprovalLink()).isEqualTo("https://example.com/approvals/signed-token");
        }
    }
}
