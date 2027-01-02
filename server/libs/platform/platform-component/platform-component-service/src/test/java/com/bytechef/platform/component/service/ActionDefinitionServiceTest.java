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

package com.bytechef.platform.component.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.BasePerformFunction;
import com.bytechef.component.definition.ActionDefinition.BaseResumePerformFunction;
import com.bytechef.component.definition.ActionDefinition.BeforeSuspendConsumer;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ActionDefinition.OutputFunction;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.DynamicOptionsProperty;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.OutputDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.aspect.TokenRefreshAspect;
import com.bytechef.platform.component.aspect.TokenRefreshHandler;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.LogEntryBufferAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsSseStreamResponsePerformFunction;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
public class ActionDefinitionServiceTest {

    private ActionContext actionContext;
    private com.bytechef.component.definition.ActionDefinition actionDefinition;
    private ActionDefinitionServiceImpl actionDefinitionService;
    private ComponentDefinitionRegistry componentDefinitionRegistry;
    private ContextFactory contextFactory;

    @BeforeEach
    void beforeEach() {
        componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);

        contextFactory = mock(ContextFactory.class);

        actionDefinitionService =
            new ActionDefinitionServiceImpl(componentDefinitionRegistry, contextFactory, List.of());

        actionContext = mock(ActionContext.class, withSettings().extraInterfaces(LogEntryBufferAware.class));
        actionDefinition = mock(com.bytechef.component.definition.ActionDefinition.class);

        when(componentDefinitionRegistry.getActionDefinition("example", 1, "perform")).thenReturn(actionDefinition);
        when(actionDefinition.getResumePerform()).thenReturn(Optional.empty());
        when(
            contextFactory.createActionContext(
                any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), any()))
                    .thenReturn(actionContext);
    }

    @Disabled
    @Test
    public void testGetComponentActionDefinition() {
        // TODO
    }

    @Disabled
    @Test
    public void testGetComponentActionDefinitions() {
        // TODO
    }

    @Test
    void testExecutePerformPassesThePausableTestRunFlagToTheActionContext() {
        MultipleConnectionsPerformFunction performFunction =
            (inputParameters, componentConnections, extensions, context) -> "ok";

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        actionDefinitionService.executePerform(
            "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), Map.of(), Map.of(), null, true,
            null, null, null, null, true);

        verify(contextFactory).createActionContext(
            "example", 1, "perform", null, null, 1L, 10L, "workflow1", null, null, null, true, true, null);
    }

    @Test
    void testExecutePerformPassesTheIdempotencyKeyToThePerformFunction() {
        stubActionContextWithIdempotencyKey();

        PerformFunction performFunction =
            (inputParameters, connectionParameters, context) -> context.getIdempotencyKey();
        MultipleConnectionsPerformFunction multipleConnectionsPerformFunction =
            (inputParameters, componentConnections, extensions, context) -> context.getIdempotencyKey();

        for (BasePerformFunction basePerformFunction : List.of(performFunction, multipleConnectionsPerformFunction)) {
            doReturn(Optional.of(basePerformFunction)).when(actionDefinition)
                .getPerform();

            assertThat(executePerform(null, "step-key")).isEqualTo("step-key");
        }
    }

    @Test
    void testExecutePerformPassesTheIdempotencyKeyToTheResumePerformFunction() {
        stubActionContextWithIdempotencyKey();

        List<String> idempotencyKeys = new ArrayList<>();

        ResumePerformFunction resumePerformFunction =
            (inputParameters, connectionParameters, continueParameters, data, context) -> {
                idempotencyKeys.add(context.getIdempotencyKey());

                return null;
            };
        MultipleConnectionsResumePerformFunction multipleConnectionsResumePerformFunction =
            (inputParameters, connections, extensions, continueParameters, data, context) -> {
                idempotencyKeys.add(context.getIdempotencyKey());

                return null;
            };

        for (BaseResumePerformFunction baseResumePerformFunction : List.of(
            resumePerformFunction, multipleConnectionsResumePerformFunction)) {

            doReturn(Optional.of(baseResumePerformFunction)).when(actionDefinition)
                .getResumePerform();

            executePerform(Map.of("key", "value"), "step-key");
        }

        assertThat(idempotencyKeys).containsExactly("step-key", "step-key");
    }

    @Test
    void testEveryExecutePerformOverloadRefreshesTheToken() {
        ComponentConnection expiredComponentConnection = new ComponentConnection(
            "example", 1, 1L, Map.of("token", "expired"), AuthorizationType.OAUTH2_AUTHORIZATION_CODE);
        ComponentConnection refreshedComponentConnection = new ComponentConnection(
            "example", 1, 1L, Map.of("token", "refreshed"), AuthorizationType.OAUTH2_AUTHORIZATION_CODE);
        TokenRefreshHandler tokenRefreshHandler = mock(TokenRefreshHandler.class);

        when(tokenRefreshHandler.shouldRefresh(any(), any(), any())).thenReturn(true);
        when(tokenRefreshHandler.refreshCredentials(same(expiredComponentConnection), any()))
            .thenReturn(refreshedComponentConnection);

        stubActionContextWithIdempotencyKey();

        List<String> idempotencyKeys = new ArrayList<>();

        PerformFunction performFunction = (inputParameters, connectionParameters, context) -> {
            idempotencyKeys.add(context.getIdempotencyKey());

            if ("expired".equals(connectionParameters.getString("token"))) {
                throw new ProviderException(401, "Unauthorized");
            }

            return "ok";
        };

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        AspectJProxyFactory aspectJProxyFactory = new AspectJProxyFactory(actionDefinitionService);

        aspectJProxyFactory.setProxyTargetClass(true);
        aspectJProxyFactory.addAspect(new TokenRefreshAspect(contextFactory, tokenRefreshHandler));

        ActionDefinitionService proxiedActionDefinitionService = aspectJProxyFactory.getProxy();
        Map<String, ComponentConnection> componentConnections = Map.of("example", expiredComponentConnection);

        assertThat(
            proxiedActionDefinitionService.executePerform(
                "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), componentConnections, Map.of(),
                null, false, null, null, null, null)).isEqualTo("ok");
        assertThat(
            proxiedActionDefinitionService.executePerform(
                "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), componentConnections, Map.of(),
                null, false, null, null, null, null, true)).isEqualTo("ok");
        assertThat(
            proxiedActionDefinitionService.executePerform(
                "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), componentConnections, Map.of(),
                null, false, null, null, null, null, false, "step-key")).isEqualTo("ok");

        verify(tokenRefreshHandler, times(3)).refreshCredentials(any(), any());

        assertThat(idempotencyKeys).containsExactly(null, null, null, null, "step-key", "step-key");
    }

    @Test
    void testExecutePerformFlushesBufferedLogEntriesAfterASuccessfulPerform() {
        MultipleConnectionsPerformFunction performFunction =
            (inputParameters, componentConnections, extensions, context) -> "ok";

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        actionDefinitionService.executePerform(
            "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), Map.of(), Map.of(), null, false,
            null, null, null, null);

        verify((LogEntryBufferAware) actionContext).flushLogEntries();
    }

    @Test
    void testExecutePerformFlushesBufferedLogEntriesWhenThePerformThrows() {
        MultipleConnectionsPerformFunction performFunction =
            (inputParameters, componentConnections, extensions, context) -> {
                throw new IllegalStateException("boom");
            };

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        assertThrows(
            RuntimeException.class, () -> actionDefinitionService.executePerform(
                "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), Map.of(), Map.of(), null,
                false, null, null, null, null));

        verify((LogEntryBufferAware) actionContext).flushLogEntries();
    }

    @Test
    void testExecutePerformDispatchesAMultipleConnectionsResumePerform() {
        Map<String, ComponentConnection> componentConnections = Map.of(
            "model_1", new ComponentConnection("example", 1, 1L, Map.of(), null));
        AtomicReference<Map<String, ComponentConnection>> receivedComponentConnections = new AtomicReference<>();
        AtomicReference<Parameters> receivedExtensions = new AtomicReference<>();

        MultipleConnectionsResumePerformFunction resumePerformFunction =
            (inputParameters, connections, extensions, continueParameters, data, context) -> {
                receivedComponentConnections.set(connections);
                receivedExtensions.set(extensions);

                return "resumed";
            };

        doReturn(Optional.of(resumePerformFunction)).when(actionDefinition)
            .getResumePerform();

        Object result = actionDefinitionService.executePerform(
            "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), componentConnections,
            Map.of("clusterElements", Map.of()), null, false, null, Map.of("key", "value"), Map.of(), null);

        assertThat(result).isEqualTo("resumed");
        assertThat(receivedComponentConnections.get()).isSameAs(componentConnections);
        assertThat(receivedExtensions.get()
            .containsKey("clusterElements")).isTrue();
    }

    @Test
    void testExecutePerformReturnsASuspendRaisedWhileResuming() {
        ActionContextAware actionContextAware = mock(ActionContextAware.class);
        AtomicReference<Suspend> suspendReference = new AtomicReference<>();

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContextAware)
            .suspend(any());

        when(actionContextAware.getSuspend()).thenAnswer(invocation -> suspendReference.get());
        when(
            contextFactory.createActionContext(
                any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), any()))
                    .thenReturn(actionContextAware);

        MultipleConnectionsResumePerformFunction resumePerformFunction =
            (inputParameters, connections, extensions, continueParameters, data, context) -> {
                context.suspend(new Suspend(Map.of("pendingToolCallId", "call_2"), null));

                return null;
            };

        doReturn(Optional.of(resumePerformFunction)).when(actionDefinition)
            .getResumePerform();

        Object result = actionDefinitionService.executePerform(
            "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), Map.of(), Map.of(), null, false,
            null, Map.of("pendingToolCallId", "call_1"), Map.of(), null);

        assertThat(result).isInstanceOf(Suspend.class);

        Map<String, ?> continueParameters = ((Suspend) result).continueParameters();

        assertThat(continueParameters.get("pendingToolCallId")).isEqualTo("call_2");
    }

    @Test
    void testExecutePerformRunsBeforeSuspendWhenAStreamedActionSuspends() throws Exception {
        ActionContextAware actionContextAware = mockSuspendingActionContext();
        BeforeSuspendConsumer beforeSuspendConsumer = mock(BeforeSuspendConsumer.class);
        Instant expiresAt = Instant.parse("2026-10-02T10:00:00Z");

        when(actionContextAware.getResumeUrl()).thenReturn("https://example.com/job/resume/1");
        when(actionDefinition.getBeforeSuspend()).thenReturn(Optional.of(beforeSuspendConsumer));

        MultipleConnectionsSseStreamResponsePerformFunction performFunction =
            (inputParameters, componentConnections, extensions, context) -> new SuspendAwareSseEmitterHandler(
                emitter -> {
                    context.suspend(new Suspend(Map.of("pendingToolCallId", "call_1"), expiresAt));

                    emitter.complete();
                },
                actionContextAware);

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        Object result = actionDefinitionService.executePerform(
            "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), Map.of(), Map.of(), null, false,
            null, null, null, null);

        assertThat(result).isInstanceOf(SuspendAwareSseEmitterHandler.class);

        verify(beforeSuspendConsumer, never()).apply(any(), any(), any(), any());

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler = (SuspendAwareSseEmitterHandler) result;

        suspendAwareSseEmitterHandler.handle(mock(SseEmitter.class));

        Suspend suspend = suspendAwareSseEmitterHandler.getSuspendOrThrow(1L);

        assertThat(suspend).isNotNull();

        suspendAwareSseEmitterHandler.getSuspendOrThrow(1L);

        verify(beforeSuspendConsumer).apply(
            eq("https://example.com/job/resume/1"),
            eq(expiresAt),
            argThat(
                parameters -> "call_1".equals(parameters.getString("pendingToolCallId"))),
            same(actionContextAware));
    }

    @Test
    void testExecutePerformFailsTheStreamedSuspendWhenBeforeSuspendThrows() throws Exception {
        ActionContextAware actionContextAware = mockSuspendingActionContext();
        BeforeSuspendConsumer beforeSuspendConsumer = mock(BeforeSuspendConsumer.class);

        doAnswer(invocation -> {
            throw new IllegalStateException("hook failed");
        }).when(beforeSuspendConsumer)
            .apply(any(), any(), any(), any());

        when(actionDefinition.getBeforeSuspend()).thenReturn(Optional.of(beforeSuspendConsumer));

        MultipleConnectionsSseStreamResponsePerformFunction performFunction =
            (inputParameters, componentConnections, extensions, context) -> new SuspendAwareSseEmitterHandler(
                emitter -> {
                    context.suspend(new Suspend(Map.of("pendingToolCallId", "call_1"), null));

                    emitter.complete();
                },
                actionContextAware);

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler =
            (SuspendAwareSseEmitterHandler) actionDefinitionService.executePerform(
                "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), Map.of(), Map.of(), null,
                false, null, null, null, null);

        suspendAwareSseEmitterHandler.handle(mock(SseEmitter.class));

        assertThatThrownBy(() -> suspendAwareSseEmitterHandler.getSuspendOrThrow(1L))
            .isInstanceOf(ExecutionException.class)
            .hasRootCauseMessage("hook failed");
    }

    @Test
    void testExecutePerformLeavesAStreamedActionWithoutBeforeSuspendUnchanged() {
        ActionContextAware actionContextAware = mockSuspendingActionContext();

        when(actionDefinition.getBeforeSuspend()).thenReturn(Optional.empty());

        MultipleConnectionsSseStreamResponsePerformFunction performFunction =
            (inputParameters, componentConnections, extensions, context) -> new SuspendAwareSseEmitterHandler(
                emitter -> {
                    context.suspend(new Suspend(Map.of("pendingToolCallId", "call_1"), null));

                    emitter.complete();
                },
                actionContextAware);

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler =
            (SuspendAwareSseEmitterHandler) actionDefinitionService.executePerform(
                "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), Map.of(), Map.of(), null,
                false, null, null, null, null);

        suspendAwareSseEmitterHandler.handle(mock(SseEmitter.class));

        Suspend suspend = suspendAwareSseEmitterHandler.getSuspendOrThrow(1L);

        assertThat(suspend).isNotNull();
        assertThat(suspend.continueParameters()
            .get("pendingToolCallId")).isEqualTo("call_1");
    }

    private Object executePerform(@Nullable Map<String, ?> continueParameters, String idempotencyKey) {
        return actionDefinitionService.executePerform(
            "example", 1, "perform", null, null, 1L, 10L, "workflow1", Map.of(), Map.of(), Map.of(), null, false,
            null, continueParameters, Map.of(), null, false, idempotencyKey);
    }

    private void stubActionContextWithIdempotencyKey() {
        when(
            contextFactory.createActionContext(
                any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), any()))
                    .thenAnswer(invocation -> {
                        ActionContext actionContextWithIdempotencyKey = mock(ActionContext.class);
                        String idempotencyKey = invocation.getArgument(13);

                        when(actionContextWithIdempotencyKey.getIdempotencyKey()).thenReturn(idempotencyKey);

                        return actionContextWithIdempotencyKey;
                    });
    }

    private ActionContextAware mockSuspendingActionContext() {
        ActionContextAware actionContextAware = mock(ActionContextAware.class);
        AtomicReference<Suspend> suspendReference = new AtomicReference<>();

        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContextAware)
            .suspend(any());

        when(actionContextAware.getSuspend()).thenAnswer(invocation -> suspendReference.get());
        when(
            contextFactory.createActionContext(
                any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(),
                anyBoolean(), any()))
                    .thenReturn(actionContextAware);

        return actionContextAware;
    }

    @Test
    void testExecuteOptionsPassesTheWorkflowIdToTheContext() throws Exception {
        stubOptionsFunction();

        actionDefinitionService.executeOptions(
            "dataTable", 1, "getRecord", "table", Map.of(), List.of(), null, (ComponentConnection) null, "workflow-1");

        verify(contextFactory).createActionContext(
            "dataTable", 1, "getRecord", null, null, null, null, "workflow-1", null, null, null, true);
    }

    @Test
    void testExecuteMultipleConnectionsOptionsPassesTheWorkflowIdToTheContext() throws Exception {
        stubOptionsFunction();

        actionDefinitionService.executeOptions(
            "dataTable", 1, "getRecord", "table", Map.of(), List.of(), null, Map.of(), Map.of(), "workflow-1");

        verify(contextFactory).createActionContext(
            "dataTable", 1, "getRecord", null, null, null, null, "workflow-1", null, null, null, true);
    }

    @Test
    void testExecuteOutputPassesTheWorkflowIdToTheContext() {
        com.bytechef.component.definition.ActionDefinition dataTableActionDefinition = mock(
            com.bytechef.component.definition.ActionDefinition.class);
        OutputDefinition outputDefinition = mock(OutputDefinition.class);
        OutputFunction outputFunction = (inputParameters, connectionParameters, context) -> null;

        when(componentDefinitionRegistry.getActionDefinition("dataTable", 1, "getRecord"))
            .thenReturn(dataTableActionDefinition);
        doReturn(Optional.of(outputDefinition)).when(dataTableActionDefinition)
            .getOutputDefinition();
        doReturn(Optional.of(outputFunction)).when(outputDefinition)
            .getOutput();

        actionDefinitionService.executeOutput("dataTable", 1, "getRecord", Map.of(), Map.of(), "workflow-1");

        verify(contextFactory).createActionContext(
            eq("dataTable"), eq(1), eq("getRecord"), isNull(), isNull(), isNull(), isNull(), eq("workflow-1"),
            isNull(), isNull(), isNull(), eq(true));
    }

    private void stubOptionsFunction() throws Exception {
        DynamicOptionsProperty<?> dynamicOptionsProperty = mock(
            DynamicOptionsProperty.class, withSettings().extraInterfaces(Property.class));
        OptionsDataSource<?> optionsDataSource = mock(OptionsDataSource.class);
        OptionsFunction<String> optionsFunction =
            (inputParameters, connectionParameters, lookupDependsOnPaths, searchText, context) -> List.of();

        doReturn(dynamicOptionsProperty).when(componentDefinitionRegistry)
            .getActionProperty(eq("dataTable"), eq(1), eq("getRecord"), eq("table"), any(), any(), any(), any());
        doReturn(Optional.of(optionsDataSource)).when(dynamicOptionsProperty)
            .getOptionsDataSource();
        doReturn(optionsFunction).when(optionsDataSource)
            .getOptions();
    }
}
