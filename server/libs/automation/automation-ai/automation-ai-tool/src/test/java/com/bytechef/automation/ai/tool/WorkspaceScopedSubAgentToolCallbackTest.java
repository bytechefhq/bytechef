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

package com.bytechef.automation.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.tool.CoreAgentType;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.workflow.CallableWorkflowCheck;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.automation.configuration.workflow.WorkflowKindChecker;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.databind.exc.MismatchedInputException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkspaceScopedSubAgentToolCallbackTest {

    private static final String CAPTURE_KEY = "bytechef.workflowEditor.persistedWorkflows";

    private ContextCapturingDelegate delegate;
    private WorkspaceScopedSubAgentToolCallback toolCallback;
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    @BeforeEach
    void beforeEach() {
        when(workspaceFacade.getMyWorkspaces()).thenReturn(
            List.of(new Workspace(42L, "Workspace 42"), new Workspace(43L, "Workspace 43")));

        delegate = new ContextCapturingDelegate();

        toolCallback = new WorkspaceScopedSubAgentToolCallback(delegate, workspaceFacade);
    }

    @Nested
    class Kind {

        private WorkflowKindChecker appCallableChecker;
        private WorkflowKindChecker apiEndpointChecker;
        private FakeSpecialist fakeSpecialist;
        private WorkflowKindChecker scheduledChecker;

        @BeforeEach
        void beforeEach() {
            appCallableChecker = checker(WorkflowKind.APP_CALLABLE);
            apiEndpointChecker = checker(WorkflowKind.API_ENDPOINT);
            fakeSpecialist = new FakeSpecialist();
            scheduledChecker = checker(WorkflowKind.SCHEDULED);
        }

        @Test
        void testWithoutCheckersTheSchemaHasNoKind() {
            WorkspaceScopedSubAgentToolCallback toolCallback = new WorkspaceScopedSubAgentToolCallback(
                fakeSpecialist, workspaceFacade);

            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            assertThat(toolDefinition.inputSchema())
                .doesNotContain("\"kind\"")
                .doesNotContain("appCallable");
        }

        @Test
        void testWithCheckersTheSchemaOffersOnlyTheirKinds() {
            WorkspaceScopedSubAgentToolCallback toolCallback = new WorkspaceScopedSubAgentToolCallback(
                fakeSpecialist, workspaceFacade, List.of(scheduledChecker));

            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            assertThat(toolDefinition.inputSchema())
                .contains("\"kind\"")
                .contains("\"SCHEDULED\"")
                .doesNotContain("\"APP_CALLABLE\"")
                .doesNotContain("appCallable");
            assertThat(JsonUtils.readMap(toolDefinition.inputSchema())).containsKey("properties");
        }

        @Test
        void testAppCallableAppendsTheInstructionAndFlagsTheForwardedContextButForwardsOnlyTheRequest() {
            kindToolCallback().call(input("APP_CALLABLE"));

            assertThat(fakeSpecialist.capturedInput)
                .startsWith("{\"request\":\"Build a greeting workflow")
                .contains("workflow/v1/newWorkflowCall")
                .contains("workflow/v1/responseToWorkflowCall")
                .contains("an inputSchema parameter that is a string holding a JSON Schema")
                .contains("an outputSchema parameter that is a string holding a JSON Schema")
                .doesNotContain("APP_CALLABLE")
                .doesNotContain("workspaceId");
            assertThat(fakeSpecialist.capturedContext)
                .containsEntry(WorkspaceScopedSubAgentToolCallback.APP_CALLABLE_KEY, true)
                .containsKey(CAPTURE_KEY);
        }

        @Test
        void testNoKindSkipsCheck() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            String result = kindToolCallback().call(
                "{\"request\": \"Build a greeting workflow\", \"workspaceId\": 42, " +
                    "\"environment\": \"DEVELOPMENT\"}");

            assertThat(result).isEqualTo("Built it.");
            assertThat(fakeSpecialist.capturedInput).isEqualTo("{\"request\":\"Build a greeting workflow\"}");
            assertThat(fakeSpecialist.capturedContext)
                .doesNotContainKey(WorkspaceScopedSubAgentToolCallback.APP_CALLABLE_KEY)
                .doesNotContainKey(CAPTURE_KEY);

            verify(appCallableChecker, never()).check(anyString());
            verify(apiEndpointChecker, never()).check(anyString());
            verify(scheduledChecker, never()).check(anyString());
        }

        @Test
        void testUnknownKindIsToolError() {
            String result = kindToolCallback().call(input("NOPE"));

            assertThat(result)
                .contains("\"error\"")
                .contains("Unknown kind 'NOPE'")
                .contains("APP_CALLABLE, API_ENDPOINT, SCHEDULED");
            assertThat(fakeSpecialist.capturedInput).isNull();
        }

        @Test
        void testAKindWithoutACheckerOnThisEditionIsToolError() {
            WorkspaceScopedSubAgentToolCallback toolCallback = new WorkspaceScopedSubAgentToolCallback(
                fakeSpecialist, workspaceFacade, List.of(scheduledChecker));

            String result = toolCallback.call(input("APP_CALLABLE"));

            assertThat(result)
                .contains("\"error\"")
                .contains("Unknown kind 'APP_CALLABLE'")
                .contains("Supported: SCHEDULED");
            assertThat(fakeSpecialist.capturedInput).isNull();
        }

        @Test
        void testKindApiEndpointAppendsInstructionAndChecks() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(apiEndpointChecker.check("wf-1")).thenReturn(new CallableWorkflowCheck(List.of(), null));
            when(apiEndpointChecker.fetchWorkflowUuid("wf-1")).thenReturn(Optional.of("uuid-1"));

            String result = kindToolCallback().call(input("API_ENDPOINT"));

            assertThat(fakeSpecialist.capturedInput)
                .contains("apiPlatform/v1/newApiRequest")
                .contains("apiPlatform/v1/responseToAPIRequest")
                .contains("responseType")
                .contains("headers, parameters and body")
                .contains("SUCCESS, INVALID_INPUT, INTERNAL_ERROR or FORBIDDEN")
                .contains("a response parameter")
                .contains("success, invalidInput, internalError or forbidden")
                .contains("JSON body")
                .doesNotContain("TIMEOUT")
                .contains("DRAFT");
            assertThat(fakeSpecialist.capturedContext)
                .containsEntry(WorkspaceScopedSubAgentToolCallback.APP_CALLABLE_KEY, true);
            assertThat(result)
                .startsWith("Built it.")
                .contains("API endpoint workflow: wf-1 (uuid uuid-1).")
                .contains("Publish the project, then createAppApiCollection / createAppApiEndpoint.");

            verify(apiEndpointChecker).check("wf-1");
            verify(appCallableChecker, never()).check(anyString());
            verify(scheduledChecker, never()).check(anyString());
        }

        @Test
        void testKindApiEndpointReportsTheCheckersProblems() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(apiEndpointChecker.check("wf-1")).thenReturn(
                new CallableWorkflowCheck(
                    List.of("trigger is manual/v1/manual, not apiPlatform/v1/newApiRequest"), null));

            String result = kindToolCallback().call(input("API_ENDPOINT"));

            assertThat(result)
                .contains("\"error\"")
                .contains("The workflow was saved but it is not an API endpoint workflow")
                .contains("workflowId wf-1: trigger is manual/v1/manual, not apiPlatform/v1/newApiRequest")
                .contains("Call buildWorkflow again with kind API_ENDPOINT");
        }

        @Test
        void testKindScheduledReportsMissingDataTableWrite() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(scheduledChecker.check("wf-1")).thenReturn(
                new CallableWorkflowCheck(List.of("no dataTable write task"), null));

            String result = kindToolCallback().call(input("SCHEDULED"));

            assertThat(fakeSpecialist.capturedInput)
                .contains("schedule/v1/cron")
                .contains("schedule/v1/interval")
                .contains("dataTable/v1/createRecords")
                .contains("dataTable/v1/updateRecord")
                .contains("baseName");
            assertThat(result)
                .contains("\"error\"")
                .contains("The workflow was saved but it is not a scheduled workflow")
                .contains("workflowId wf-1: no dataTable write task")
                .contains("Call buildWorkflow again with kind SCHEDULED");
        }

        @Test
        void testKindScheduledNamesDeployProjectWhereTheAppLoopIsRegistered() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(scheduledChecker.check("wf-1")).thenReturn(new CallableWorkflowCheck(List.of(), null));
            when(scheduledChecker.fetchWorkflowUuid("wf-1")).thenReturn(Optional.of("uuid-1"));

            String result = kindToolCallback().call(input("SCHEDULED"));

            assertThat(result)
                .startsWith("Built it.")
                .contains(
                    "Scheduled workflow: wf-1 (uuid uuid-1). Publish the project, then call deployProject with this " +
                        "workflow uuid in enabledWorkflows.")
                .doesNotContain("promoteWorkflow");
        }

        @Test
        void testKindScheduledPointsToTheUiWithoutTheAppLoop() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(scheduledChecker.check("wf-1")).thenReturn(new CallableWorkflowCheck(List.of(), null));
            when(scheduledChecker.fetchWorkflowUuid("wf-1")).thenReturn(Optional.of("uuid-1"));

            String result = new WorkspaceScopedSubAgentToolCallback(
                fakeSpecialist, workspaceFacade, List.of(scheduledChecker)).call(input("SCHEDULED"));

            assertThat(result)
                .startsWith("Built it.")
                .contains(
                    "Scheduled workflow: wf-1 (uuid uuid-1). Publish the project, then deploy it in the ByteChef UI " +
                        "with this workflow enabled.")
                .doesNotContain("deployProject")
                .doesNotContain("promoteWorkflow");
        }

        @Test
        void testKindScheduledNamesSeveralUuidsInThePlural() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1", "wf-2");

            when(scheduledChecker.check(anyString())).thenReturn(new CallableWorkflowCheck(List.of(), null));
            when(scheduledChecker.fetchWorkflowUuid("wf-1")).thenReturn(Optional.of("uuid-1"));
            when(scheduledChecker.fetchWorkflowUuid("wf-2")).thenReturn(Optional.of("uuid-2"));

            String result = kindToolCallback().call(input("SCHEDULED"));

            assertThat(result)
                .contains("Scheduled workflows: wf-1 (uuid uuid-1), wf-2 (uuid uuid-2).")
                .contains("call deployProject with these workflow uuids in enabledWorkflows");
        }

        @Test
        void testKindScheduledDropsTheUuidPhraseWhenNoneResolves() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(scheduledChecker.check("wf-1")).thenReturn(new CallableWorkflowCheck(List.of(), null));
            when(scheduledChecker.fetchWorkflowUuid("wf-1")).thenThrow(new IllegalStateException("db down"));

            String result = kindToolCallback().call(input("SCHEDULED"));

            assertThat(result)
                .contains(
                    "Scheduled workflow: wf-1. Publish the project, then call deployProject with the workflow enabled.")
                .doesNotContain("uuid")
                .doesNotContain("db down");
        }

        @Test
        void testTwoCheckersOfOneKindKeepTheFirstAndWarn() {
            WorkflowKindChecker otherScheduledChecker = checker(WorkflowKind.SCHEDULED);
            ch.qos.logback.classic.Logger callbackLogger =
                (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(WorkspaceScopedSubAgentToolCallback.class);
            ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

            listAppender.start();
            callbackLogger.addAppender(listAppender);

            try {
                WorkspaceScopedSubAgentToolCallback toolCallback = new WorkspaceScopedSubAgentToolCallback(
                    fakeSpecialist, workspaceFacade, List.of(scheduledChecker, otherScheduledChecker));

                fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

                when(scheduledChecker.check("wf-1")).thenReturn(new CallableWorkflowCheck(List.of(), null));

                toolCallback.call(input("SCHEDULED"));
            } finally {
                callbackLogger.detachAppender(listAppender);
            }

            verify(scheduledChecker).check("wf-1");
            verify(otherScheduledChecker, never()).check(anyString());

            assertThat(listAppender.list)
                .anySatisfy(loggingEvent -> {
                    assertThat(loggingEvent.getLevel()).isEqualTo(Level.WARN);
                    assertThat(loggingEvent.getFormattedMessage())
                        .contains("Workflow kind SCHEDULED is claimed by both");
                });
        }

        @Test
        void testACallableWorkflowPassesAndIsMarked() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(appCallableChecker.check("wf-1")).thenReturn(new CallableWorkflowCheck(List.of(), "{}"));

            String result = kindToolCallback().call(input("APP_CALLABLE"));

            assertThat(result)
                .startsWith("Built it.")
                .contains("App-callable: wf-1.")
                .contains("call deployProject");
        }

        @Test
        void testAManualTriggerFailsNamingTheWorkflowWhichStaysSaved() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(appCallableChecker.check("wf-1")).thenReturn(
                new CallableWorkflowCheck(
                    List.of("no Call-workflow trigger: the trigger must be workflow/v1/newWorkflowCall"), null));

            String result = kindToolCallback().call(input("APP_CALLABLE"));

            assertThat(result)
                .contains("\"error\"")
                .contains("The workflow was saved but an app cannot call it")
                .contains("workflowId wf-1: no Call-workflow trigger")
                .contains("Call buildWorkflow again with kind APP_CALLABLE");
        }

        @Test
        void testAnUnreadableSchemaFailsNamingTheWorkflow() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(appCallableChecker.check("wf-1")).thenReturn(
                new CallableWorkflowCheck(List.of("unreadable inputSchema: The schema is not valid JSON"),
                    "{not json"));

            assertThat(kindToolCallback().call(input("APP_CALLABLE")))
                .contains("workflowId wf-1: unreadable inputSchema");
        }

        @Test
        void testNothingPersistedPassesTheReplyThrough() {
            String result = kindToolCallback().call(input("APP_CALLABLE"));

            assertThat(result).isEqualTo("Built it.");
        }

        @Test
        void testEachDistinctCapturedWorkflowIsCheckedOnceAndOnlyFailuresAreNamed() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1", "wf-1", "wf-2");

            when(appCallableChecker.check("wf-1")).thenReturn(new CallableWorkflowCheck(List.of(), "{}"));
            when(appCallableChecker.check("wf-2")).thenReturn(
                new CallableWorkflowCheck(
                    List.of("no Call-workflow trigger: the trigger must be workflow/v1/newWorkflowCall"), null));

            String result = kindToolCallback().call(input("APP_CALLABLE"));

            assertThat(result)
                .contains("workflowId wf-2")
                .doesNotContain("workflowId wf-1");

            verify(appCallableChecker, times(1)).check("wf-1");
            verify(appCallableChecker, times(1)).check("wf-2");
        }

        @Test
        void testACheckerFailingWithAJacksonExceptionIsReportedAsNotCheckedWithoutItsText() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1");

            when(appCallableChecker.check("wf-1")).thenThrow(
                MismatchedInputException.from(
                    null, String.class, "Cannot deserialize value of type `java.lang.String` from Object value"));

            String result = kindToolCallback().call(input("APP_CALLABLE"));

            assertThat(result)
                .contains("The workflow was saved but an app cannot call it")
                .contains("workflowId wf-1: could not be checked")
                .contains("Call buildWorkflow again")
                .doesNotContain("Invalid tool input")
                .doesNotContain("Cannot deserialize");
        }

        @Test
        void testACheckerFailingForOneWorkflowStillChecksTheOthers() {
            fakeSpecialist.persistedWorkflowIds = List.of("wf-1", "wf-2");

            when(appCallableChecker.check("wf-1"))
                .thenThrow(new IllegalStateException("connection refused: db-7"));
            when(appCallableChecker.check("wf-2")).thenReturn(new CallableWorkflowCheck(List.of(), "{}"));

            String result = kindToolCallback().call(input("APP_CALLABLE"));

            assertThat(result)
                .contains("workflowId wf-1: could not be checked")
                .doesNotContain("workflowId wf-2")
                .doesNotContain("connection refused");

            verify(appCallableChecker, times(1)).check("wf-2");
        }

        private static WorkflowKindChecker checker(WorkflowKind workflowKind) {
            WorkflowKindChecker workflowKindChecker = mock(WorkflowKindChecker.class);

            when(workflowKindChecker.kind()).thenReturn(workflowKind);

            return workflowKindChecker;
        }

        private WorkspaceScopedSubAgentToolCallback kindToolCallback() {
            return new WorkspaceScopedSubAgentToolCallback(
                fakeSpecialist, workspaceFacade,
                List.of(appCallableChecker, apiEndpointChecker, scheduledChecker));
        }

        private static String input(String kind) {
            return "{\"request\": \"Build a greeting workflow\", \"workspaceId\": 42, " +
                "\"environment\": \"DEVELOPMENT\", \"kind\": \"" + kind + "\"}";
        }
    }

    @Test
    void testToolDefinitionKeepsDelegateNameAndExtendsSchema() {
        assertThat(toolCallback.getToolDefinition()
            .name()).isEqualTo("unknown");
        assertThat(toolCallback.getToolDefinition()
            .inputSchema()).contains("workspaceId")
                .contains("environment");
    }

    @Test
    void testSchemaKeepsTheDelegatePropertiesAndRequiredFields() {
        SchemaDelegate schemaDelegate = new SchemaDelegate(
            "{\"type\": \"object\", \"properties\": {\"request\": {\"type\": \"string\"}, " +
                "\"projectId\": {\"type\": \"integer\"}, \"workflowId\": {\"type\": \"string\"}}, " +
                "\"required\": [\"request\"]}");

        Map<String, ?> inputSchema = JsonUtils.readMap(
            new WorkspaceScopedSubAgentToolCallback(schemaDelegate, workspaceFacade).getToolDefinition()
                .inputSchema());

        assertThat(inputSchema).extractingByKey("properties")
            .asInstanceOf(InstanceOfAssertFactories.MAP)
            .containsOnlyKeys("request", "projectId", "workflowId", "workspaceId", "environment");
        assertThat(inputSchema).extractingByKey("required")
            .asInstanceOf(InstanceOfAssertFactories.LIST)
            .containsExactly("request");
    }

    @Test
    void testForwardsTheDelegateFieldsWithoutWorkspaceIdAndEnvironment() {
        SchemaDelegate schemaDelegate = new SchemaDelegate(
            "{\"type\": \"object\", \"properties\": {\"request\": {\"type\": \"string\"}, " +
                "\"projectId\": {\"type\": \"integer\"}}, \"required\": [\"request\"]}");

        String result = new WorkspaceScopedSubAgentToolCallback(schemaDelegate, workspaceFacade).call(
            "{\"request\": \"import\", \"projectId\": 7, \"workspaceId\": 42, \"environment\": \"PRODUCTION\"}");

        assertThat(result).isEqualTo("done");
        assertThat(new HashMap<String, Object>(JsonUtils.readMap(schemaDelegate.capturedInput)))
            .isEqualTo(Map.of("request", "import", "projectId", 7));
    }

    @Test
    void testDelegateWithoutARequestFieldReceivesItsOwnFields() {
        SchemaDelegate schemaDelegate = new SchemaDelegate(
            "{\"type\": \"object\", \"properties\": {\"mcpServerId\": {\"type\": \"integer\"}}, " +
                "\"required\": [\"mcpServerId\"]}");

        String result = new WorkspaceScopedSubAgentToolCallback(schemaDelegate, workspaceFacade).call(
            "{\"mcpServerId\": 5, \"workspaceId\": 42, \"environment\": \"DEVELOPMENT\"}");

        assertThat(result).isEqualTo("done");
        assertThat(new HashMap<String, Object>(JsonUtils.readMap(schemaDelegate.capturedInput)))
            .isEqualTo(Map.of("mcpServerId", 5));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\"42\"", "\" 42 \"", "42.0"
    })
    void testNumericStringAndIntegralWorkspaceIdsAreAccepted(String workspaceIdJson) {
        String result = toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": " + workspaceIdJson
            + ", \"environment\": \"DEVELOPMENT\"}");

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 42L);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "42.5", "\"42.5\"", "true", "[42]", "{\"id\": 42}"
    })
    void testFractionalAndNonNumericWorkspaceIdsAreRejected(String workspaceIdJson) {
        String result = toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": " + workspaceIdJson
            + ", \"environment\": \"DEVELOPMENT\"}");

        assertThat(result)
            .contains("error")
            .contains("workspaceId must be an integer");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testNonIntegerWorkspaceIdReturnsError() {
        String result = toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": \"abc\"}");

        assertThat(result)
            .contains("error")
            .contains("workspaceId must be an integer");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testBlankRequestReturnsError() {
        String result = toolCallback.call("{\"request\": \" \"}");

        assertThat(result)
            .contains("error")
            .contains("request is required");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testExplicitWorkspaceIdIsForwardedToDelegateContext() {
        String result =
            toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"DEVELOPMENT\"}");

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 42L)
            .containsEntry(AgentToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 42L);
        assertThat(delegate.capturedInput).contains("list servers");
    }

    @Test
    void testDelegateRunsInTheResolvedEnvironmentAndThePreviousOneIsRestored() {
        EnvironmentContext.set(Environment.DEVELOPMENT);

        try {
            toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"STAGING\"}");

            assertThat(delegate.capturedEnvironment).isEqualTo(Environment.STAGING);
            assertThat(EnvironmentContext.fetchCurrentEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        } finally {
            EnvironmentContext.clear();
        }
    }

    @Test
    void testDelegateRunsInTheResolvedEnvironmentWhenNoneWasBound() {
        toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"PRODUCTION\"}");

        assertThat(delegate.capturedEnvironment).isEqualTo(Environment.PRODUCTION);
        assertThat(EnvironmentContext.fetchCurrentEnvironment()).isNull();
    }

    @Test
    void testOmittedEnvironmentWithoutAnApiKeyOrChatEnvironmentAsksForOne() {
        String result = toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": 42}");

        assertThat(result).contains("environment is required - ask the user");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testExplicitEnvironmentIsForwardedToDelegateContext() {
        String result = toolCallback.call(
            "{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"PRODUCTION\"}");

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L)
            .containsEntry(AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L);
    }

    @Test
    void testExplicitEnvironmentIsCaseInsensitive() {
        String result = toolCallback.call(
            "{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"staging\"}");

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);
    }

    @Test
    void testUnknownEnvironmentReturnsError() {
        String result = toolCallback.call(
            "{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"NOPE\"}");

        assertThat(result).contains("error")
            .contains("Unknown environment")
            .contains("NOPE");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testForwardsWorkspaceIdUnderAgentToolInvocationContextKeyToo() {
        String result =
            toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"DEVELOPMENT\"}");

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AgentToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 42L);
    }

    @Test
    void testChatWorkspaceIsUsedWhenNoWorkspaceIdIsGiven() {
        String result = toolCallback.call(
            "{\"request\": \"list servers\"}",
            new ToolContext(
                Map.of(
                    AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L,
                    AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 0L)));

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L)
            .containsEntry(AgentToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L);
    }

    @Test
    void testExplicitWorkspaceIdOtherThanTheChatWorkspaceIsRejected() {
        String result = toolCallback.call(
            "{\"request\": \"list servers\", \"workspaceId\": 42}",
            new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L)));

        assertThat(result).contains("error")
            .contains("Workspace 42 is not the workspace 7 this conversation is scoped to.");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testMalformedChatEnvironmentReturnsErrorInsteadOfDefaulting() {
        String result = toolCallback.call(
            "{\"request\": \"list servers\"}",
            new ToolContext(
                Map.of(
                    AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L,
                    AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, "not-a-number")));

        assertThat(result).contains("error")
            .contains("environment of this conversation could not be determined");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testExplicitWorkspaceIdTheCallerIsNotAMemberOfIsRejected() {
        String result = toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": 99}");

        assertThat(result).contains("error")
            .contains("Workspace 99 is not accessible to the caller.");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testMissingWorkspacePointsToListWorkspaces() {
        String result = toolCallback.call("{\"request\": \"list servers\"}");

        assertThat(result).contains("error")
            .contains("listWorkspaces");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testWrapsPlainToolCallbackDelegate() {
        PlainCopilotDelegate copilotDelegate = new PlainCopilotDelegate();

        WorkspaceScopedSubAgentToolCallback copilotToolCallback =
            new WorkspaceScopedSubAgentToolCallback(copilotDelegate, workspaceFacade);

        String result = copilotToolCallback
            .call("{\"request\": \"list tables\", \"workspaceId\": 43, \"environment\": \"DEVELOPMENT\"}");

        assertThat(result).isEqualTo("delegated");
        assertThat(copilotToolCallback.getToolDefinition()
            .name()).isEqualTo("data_table_agent");
        assertThat(copilotToolCallback.getToolDefinition()
            .inputSchema()).contains("workspaceId");
        assertThat(copilotDelegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 43L)
            .containsEntry(AgentToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 43L);
    }

    @Test
    void testNoAiProviderReturnsTheExceptionMessage() {
        ChatModelUnavailableException exception = ChatModelUnavailableException.noProviderEnabled(0);

        ToolCallback failingDelegate = new FailingDelegate(exception);

        String result = new WorkspaceScopedSubAgentToolCallback(failingDelegate, workspaceFacade).call(
            "{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"DEVELOPMENT\"}");

        Map<String, ?> resultMap = JsonUtils.readMap(result);

        assertThat(resultMap.get("error")).isEqualTo(exception.getMessage());
        assertThat(String.valueOf(resultMap.get("error"))).startsWith("No AI provider is enabled in environment 0");
    }

    @Test
    void testOtherFailuresStillReturnOnlyTheClassName() {
        ToolCallback failingDelegate = new FailingDelegate(new IllegalStateException("secret"));

        String result = new WorkspaceScopedSubAgentToolCallback(failingDelegate, workspaceFacade).call(
            "{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"DEVELOPMENT\"}");

        assertThat(result).contains("IllegalStateException")
            .doesNotContain("secret");
    }

    private static final class FailingDelegate implements ToolCallback {

        private final RuntimeException failure;

        private FailingDelegate(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("failing_agent")
                .description("Always fails.")
                .inputSchema("{\"type\": \"object\", \"properties\": {\"request\": {\"type\": \"string\"}}}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            throw failure;
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            throw failure;
        }
    }

    private static final class ContextCapturingDelegate implements ToolCallback {

        private Map<String, Object> capturedContext;
        private Environment capturedEnvironment;
        private String capturedInput;

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name(CoreAgentType.UNKNOWN.key())
                .description("Manages project deployments.")
                .inputSchema(
                    "{\"type\": \"object\", \"properties\": {\"request\": {\"type\": \"string\"}}, \"required\": [\"request\"]}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            capturedInput = toolInput;
            capturedContext = toolContext == null ? null : toolContext.getContext();
            capturedEnvironment = EnvironmentContext.fetchCurrentEnvironment();

            return "done";
        }
    }

    private static final class PlainCopilotDelegate implements ToolCallback {

        private Map<String, Object> capturedContext;

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("data_table_agent")
                .description("Delegates data table work.")
                .inputSchema("{\"type\": \"object\", \"properties\": {\"request\": {\"type\": \"string\"}}}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            capturedContext = toolContext == null ? null : toolContext.getContext();

            return "delegated";
        }
    }

    private static final class SchemaDelegate implements ToolCallback {

        private final String inputSchema;
        private String capturedInput;

        private SchemaDelegate(String inputSchema) {
            this.inputSchema = inputSchema;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("schema_agent")
                .description("Delegates with its own schema.")
                .inputSchema(inputSchema)
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            capturedInput = toolInput;

            return "done";
        }
    }

    private static final class FakeSpecialist implements ToolCallback {

        private Map<String, Object> capturedContext;
        private String capturedInput;
        private List<String> persistedWorkflowIds = List.of();

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("buildWorkflow")
                .description("Builds workflows.")
                .inputSchema(
                    "{\"type\": \"object\", \"properties\": {\"request\": {\"type\": \"string\"}}, " +
                        "\"required\": [\"request\"]}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        @SuppressWarnings("unchecked")
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            capturedInput = toolInput;
            capturedContext = toolContext == null ? Map.of() : toolContext.getContext();

            Object holder = capturedContext.get(CAPTURE_KEY);

            if (holder instanceof List<?> captures) {
                for (String workflowId : persistedWorkflowIds) {
                    Map<String, Object> entry = new HashMap<>();

                    entry.put("workflowId", workflowId);

                    ((List<Map<String, Object>>) captures).add(entry);
                }
            }

            return "Built it.";
        }
    }
}
