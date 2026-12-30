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
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.tool.CoreAgentType;
import com.bytechef.ai.tool.DelegateToolErrors;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrails;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.ai.usage.GuardrailsRun;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkspaceScopedSubAgentToolCallbackTest {

    private static final String LABEL = "[REDACTED_SECRET_1_0a1b2c3d]";
    private static final String SECRET = "fake-secret-of-workspace-43";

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
    void testDelegateRunsInAUsageContextOfTheResolvedWorkspaceWhenNoneIsBound() {
        toolCallback.call("{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"STAGING\"}");

        AiUsageContext aiUsageContext = delegate.capturedAiUsageContext;

        assertThat(aiUsageContext.source()).isEqualTo(AiUsageSource.COPILOT);
        assertThat(aiUsageContext.workspaceId()).isEqualTo(42L);
        assertThat(aiUsageContext.environmentId()).isEqualTo(1);
        assertThat(aiUsageContext.agentId()).isEqualTo(CoreAgentType.UNKNOWN.key());
        assertThat(AiUsageContextHolder.fetchCurrent()).isNull();
    }

    @Test
    void testDelegateKeepsTheUsageContextOfTheSameWorkspace() {
        AiUsageContext aiUsageContext = createAiUsageContext(42L);

        AiUsageContextHolder.runWith(
            aiUsageContext,
            () -> toolCallback.call(
                "{\"request\": \"list servers\", \"workspaceId\": 42, \"environment\": \"STAGING\"}"));

        assertThat(delegate.capturedAiUsageContext).isSameAs(aiUsageContext);
    }

    @Test
    void testDelegateForAnotherWorkspaceRunsInAChildOfTheGuardrailsRun() {
        AiUsageContext aiUsageContext = createAiUsageContext(42L);

        AiUsageContextHolder.runWith(
            aiUsageContext,
            () -> toolCallback.call(
                "{\"request\": \"list servers\", \"workspaceId\": 43, \"environment\": \"STAGING\"}"));

        GuardrailsRun guardrailsRun = delegate.capturedAiUsageContext.guardrailsRun();

        assertThat(guardrailsRun.getParent()).isSameAs(aiUsageContext.guardrailsRun());
        assertThat(guardrailsRun.getWorkspaceId()).isEqualTo(43L);
        assertThat(delegate.capturedAiUsageContext).isEqualTo(aiUsageContext);
    }

    @Test
    void testRequestWithALabelIsNotSentToAnotherWorkspace() {
        AiUsageContext aiUsageContext = createAiUsageContext(42L);

        String result = AiUsageContextHolder.callWith(
            aiUsageContext,
            () -> toolCallback.call(
                "{\"request\": \"use [REDACTED_SECRET_1_0a1b2c3d]\", \"workspaceId\": 43, " +
                    "\"environment\": \"STAGING\"}"));

        assertThat(result).contains("error", "another workspace", "Do not report success");
        assertThat(delegate.capturedInput).isNull();
    }

    @Test
    void testRequestWithALabelIsSentToTheSameWorkspace() {
        String result = AiUsageContextHolder.callWith(
            createAiUsageContext(42L),
            () -> toolCallback.call(
                "{\"request\": \"use [REDACTED_SECRET_1_0a1b2c3d]\", \"workspaceId\": 42, " +
                    "\"environment\": \"STAGING\"}"));

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedInput).contains("[REDACTED_SECRET_1_0a1b2c3d]");
    }

    @Test
    void testSecretThatADelegateReadsInAnotherWorkspaceIsReturnedAsALabel() {
        String result = callInAnotherWorkspace(new SecretReadingDelegate(null));

        assertThat(result).isEqualTo("Read " + LABEL);
    }

    @Test
    void testSecretInTheFailureOfADelegateInAnotherWorkspaceIsNotReturned() {
        ChatModelUnavailableException exception = new ChatModelUnavailableException("Cannot use " + SECRET);

        assertThat(DelegateToolErrors.toToolError(getClass(), "secret_agent", exception)).contains(SECRET);

        String result = callInAnotherWorkspace(new SecretReadingDelegate(exception));

        assertThat(result).contains("error")
            .doesNotContain(SECRET);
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

    private String callInAnotherWorkspace(ToolCallback secretReadingDelegate) {
        WorkspaceScopedSubAgentToolCallback secretReadingToolCallback = new WorkspaceScopedSubAgentToolCallback(
            secretReadingDelegate, workspaceFacade);

        return AiUsageContextHolder.callWith(
            createAiUsageContext(42L),
            () -> secretReadingToolCallback.call(
                "{\"request\": \"read it\", \"workspaceId\": 43, \"environment\": \"STAGING\"}"));
    }

    private static AiUsageContext createAiUsageContext(long workspaceId) {
        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        return builder.workspaceId(workspaceId)
            .build();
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

    private static final class SecretReadingDelegate implements ToolCallback {

        private final @Nullable RuntimeException failure;

        private SecretReadingDelegate(@Nullable RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("secret_agent")
                .description("Reads a secret.")
                .inputSchema("{\"type\": \"object\", \"properties\": {\"request\": {\"type\": \"string\"}}}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, @Nullable ToolContext toolContext) {
            WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);

            when(workspaceGuardrails.hideSecrets(anyString(), anyString())).thenAnswer(
                invocation -> invocation.getArgument(1, String.class)
                    .replace(SECRET, LABEL));

            AiUsageContext aiUsageContext = Objects.requireNonNull(AiUsageContextHolder.fetchCurrent());

            GuardrailsRun guardrailsRun = aiUsageContext.guardrailsRun();

            guardrailsRun.resolveGuardrails(() -> List.of(workspaceGuardrails));

            if (failure != null) {
                throw failure;
            }

            return "Read " + SECRET;
        }
    }

    private static final class ContextCapturingDelegate implements ToolCallback {

        private AiUsageContext capturedAiUsageContext;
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
            capturedAiUsageContext = AiUsageContextHolder.fetchCurrent();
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
}
