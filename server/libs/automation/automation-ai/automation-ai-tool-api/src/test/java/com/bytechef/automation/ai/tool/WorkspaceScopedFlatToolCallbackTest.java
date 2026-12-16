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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.ai.mcp.tool.CreateMcpServerToolCallback;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkspaceScopedFlatToolCallbackTest {

    private static final String CREATE_MCP_SERVER_SCHEMA =
        "{\"type\": \"object\", \"properties\": {\"name\": {\"type\": \"string\"}, "
            + "\"environment\": {\"type\": \"string\", \"description\": \"Target environment\"}, "
            + "\"enabled\": {\"type\": \"boolean\"}}, \"required\": [\"name\", \"environment\"]}";

    private static final String NAME_ONLY_SCHEMA =
        "{\"type\": \"object\", \"properties\": {\"name\": {\"type\": \"string\"}}}";

    private static final String ENVIRONMENT_FIELD = "environment";

    private final JsonMapper jsonMapper = new JsonMapper();
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);
    private ContextCapturingDelegate delegate;
    private WorkspaceScopedFlatToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        when(workspaceFacade.getMyWorkspaces()).thenReturn(
            List.of(new Workspace(42L, "Workspace 42"), new Workspace(43L, "Workspace 43")));

        delegate = new ContextCapturingDelegate(CREATE_MCP_SERVER_SCHEMA);

        toolCallback = new WorkspaceScopedFlatToolCallback(delegate, workspaceFacade);
    }

    @Test
    void testToolDefinitionKeepsDelegateNameAndExtendsSchemaWithoutDroppingOriginalProperties() {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("createMcpServer");
        assertThat(toolDefinition.inputSchema())
            .contains("workspaceId")
            .contains("environment")
            .contains("name")
            .contains("enabled");
    }

    @Test
    void testToolDefinitionKeepsDelegateDeclaredEnvironmentPropertyUntouched() {
        JsonNode schemaNode = jsonMapper.readTree(toolCallback.getToolDefinition()
            .inputSchema());

        JsonNode environmentNode = schemaNode.path("properties")
            .path(ENVIRONMENT_FIELD);

        assertThat(environmentNode.path("description")
            .asString()).isEqualTo("Target environment");
        assertThat(schemaNode.path("required")
            .toString()).contains(ENVIRONMENT_FIELD);
        assertThat(schemaNode.path("properties")
            .has("workspaceId")).isTrue();
    }

    @Test
    void testToolDefinitionAddsEnvironmentWhenDelegateDoesNotDeclareIt() {
        WorkspaceScopedFlatToolCallback nameOnlyToolCallback =
            new WorkspaceScopedFlatToolCallback(new ContextCapturingDelegate(NAME_ONLY_SCHEMA), workspaceFacade);

        JsonNode schemaNode = jsonMapper.readTree(nameOnlyToolCallback.getToolDefinition()
            .inputSchema());

        JsonNode propertiesNode = schemaNode.path("properties");

        assertThat(propertiesNode.has("workspaceId")).isTrue();
        assertThat(propertiesNode.path(ENVIRONMENT_FIELD)
            .path("description")
            .asString()).contains("ask the user which one to use");
    }

    @Test
    void testExplicitWorkspaceIdIsStrippedAndDelegateDeclaredEnvironmentIsForwarded() {
        String result =
            toolCallback.call("{\"name\": \"my server\", \"environment\": \"STAGING\", \"workspaceId\": 42}");

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 42L)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);
        assertThat(delegate.capturedInput)
            .contains("my server")
            .contains("STAGING")
            .doesNotContain("workspaceId");
    }

    @Test
    void testEnvironmentIsStrippedWhenDelegateDoesNotDeclareIt() {
        ContextCapturingDelegate nameOnlyDelegate = new ContextCapturingDelegate(NAME_ONLY_SCHEMA);

        WorkspaceScopedFlatToolCallback nameOnlyToolCallback =
            new WorkspaceScopedFlatToolCallback(nameOnlyDelegate, workspaceFacade);

        String result =
            nameOnlyToolCallback.call("{\"name\": \"x\", \"environment\": \"STAGING\", \"workspaceId\": 42}");

        assertThat(result).isEqualTo("done");
        assertThat(nameOnlyDelegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);
        assertThat(nameOnlyDelegate.capturedInput)
            .doesNotContain("STAGING")
            .doesNotContain("workspaceId");
    }

    @Test
    void testCreateMcpServerReceivesItsRequiredEnvironment() {
        WorkspaceMcpServerFacade workspaceMcpServerFacade = mock(WorkspaceMcpServerFacade.class);
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getId()).thenReturn(5L);
        when(mcpServer.getName()).thenReturn("my server");
        when(mcpServer.getType()).thenReturn(PlatformType.AUTOMATION);
        when(mcpServer.getEnvironment()).thenReturn(Environment.STAGING);
        when(workspaceMcpServerFacade.createWorkspaceMcpServer(
            eq("my server"), eq(PlatformType.AUTOMATION), eq(Environment.STAGING), eq(false), isNull(), eq(42L)))
                .thenReturn(mcpServer);

        WorkspaceScopedFlatToolCallback createMcpServerToolCallback =
            new WorkspaceScopedFlatToolCallback(new CreateMcpServerToolCallback(workspaceMcpServerFacade),
                workspaceFacade);

        String result = createMcpServerToolCallback.call(
            "{\"name\": \"my server\", \"environment\": \"STAGING\", \"workspaceId\": 42}");

        assertThat(result).doesNotContain("error")
            .contains("\"mcpServerId\":5");

        verify(workspaceMcpServerFacade).createWorkspaceMcpServer(
            eq("my server"), eq(PlatformType.AUTOMATION), eq(Environment.STAGING), eq(false), isNull(), eq(42L));
    }

    @Test
    void testNonObjectInputReturnsError() {
        String result = toolCallback.call("[1, 2]");

        assertThat(result).contains("error")
            .contains("JSON object");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testMalformedInputReturnsErrorWithoutEchoingTheParserText() {
        String result = toolCallback.call("{\"name\": secret-token}");

        assertThat(result).contains("Invalid input: not valid JSON")
            .doesNotContain("secret-token");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testNonNumericWorkspaceIdReturnsError() {
        String result = toolCallback.call("{\"name\": \"my server\", \"workspaceId\": \"abc\"}");

        assertThat(result).contains("error")
            .contains("workspaceId must be");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testOmittedEnvironmentWithoutAnApiKeyOrChatEnvironmentAsksForOne() {
        String result =
            toolCallback.call("{\"name\": \"my server\", \"workspaceId\": 42}");

        assertThat(jsonMapper.readTree(result)
            .path("error")
            .asString()).startsWith("environment is required - ask the user");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testDelegateRunsWithTheResolvedEnvironmentBound() {
        toolCallback.call("{\"name\": \"my server\", \"workspaceId\": 42, \"environment\": \"STAGING\"}");

        assertThat(delegate.boundEnvironment).isEqualTo(Environment.STAGING);
        assertThat(EnvironmentContext.fetchCurrentEnvironment()).isNull();
    }

    @Test
    void testUnknownEnvironmentReturnsError() {
        String result = toolCallback.call("{\"name\": \"my server\", \"workspaceId\": 42, \"environment\": \"NOPE\"}");

        assertThat(result).contains("error")
            .contains("Unknown environment")
            .contains("NOPE");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testChatWorkspaceAndEnvironmentAreUsedWhenNotGiven() {
        String result = toolCallback.call(
            "{\"name\": \"my server\"}",
            new ToolContext(
                Map.of(
                    AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L,
                    AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L)));

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L);
    }

    @Test
    void testExplicitWorkspaceIdOtherThanTheChatWorkspaceIsRejected() {
        String result = toolCallback.call(
            "{\"name\": \"my server\", \"workspaceId\": 42}",
            new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 7L)));

        assertThat(result).contains("error")
            .contains("Workspace 42 is not the workspace 7 this conversation is scoped to.");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testExplicitWorkspaceIdTheCallerIsNotAMemberOfIsRejected() {
        String result = toolCallback.call("{\"name\": \"my server\", \"workspaceId\": 99}");

        assertThat(result).contains("error")
            .contains("Workspace 99 is not accessible to the caller.");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testMissingWorkspacePointsToListWorkspaces() {
        String result = toolCallback.call("{\"name\": \"my server\"}");

        assertThat(result).contains("error")
            .contains("listWorkspaces");
        assertThat(delegate.capturedContext).isNull();
    }

    @Test
    void testForwardsAgentToolInvocationContextFamilyUnconditionally() {
        toolCallback.call("{\"name\": \"my server\", \"environment\": \"STAGING\", \"workspaceId\": 42}");

        assertThat(delegate.capturedContext)
            .containsEntry(AgentToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 42L)
            .containsEntry(AgentToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 1L);
    }

    @Test
    void testEmptyInputToolIsHandledWithoutError() {
        String result = toolCallback.call(
            "{\"environment\": \"DEVELOPMENT\"}",
            new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 9L)));

        assertThat(result).isEqualTo("done");
        assertThat(delegate.capturedContext)
            .containsEntry(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, 9L);
    }

    @Test
    void testExecutionExceptionMessagePassesThrough() {
        delegate.failure = new ToolExecutionException(
            delegate.getToolDefinition(),
            new ExecutionException("Workflow w was not found", ProjectWorkflowErrorType.UPDATE_WORKFLOW));

        String result =
            toolCallback.call("{\"name\": \"my server\", \"workspaceId\": 42, \"environment\": \"DEVELOPMENT\"}");

        assertThat(jsonMapper.readTree(result)
            .path("error")
            .asString()).isEqualTo("Workflow w was not found");
    }

    @Test
    void testNoAiProviderMessagePassesThrough() {
        ChatModelUnavailableException exception = ChatModelUnavailableException.noProviderEnabled(0);

        delegate.failure = exception;

        String result =
            toolCallback.call("{\"name\": \"my server\", \"workspaceId\": 42, \"environment\": \"DEVELOPMENT\"}");

        assertThat(jsonMapper.readTree(result)
            .path("error")
            .asString()).isEqualTo(exception.getMessage());
    }

    @Test
    void testUnexpectedDelegateFailureIsReducedToItsClassName() {
        delegate.failure = new ToolExecutionException(
            delegate.getToolDefinition(), new IllegalStateException("secret"));

        String result =
            toolCallback.call("{\"name\": \"my server\", \"workspaceId\": 42, \"environment\": \"DEVELOPMENT\"}");

        assertThat(result)
            .contains("IllegalStateException")
            .doesNotContain("secret");
    }

    private static final class ContextCapturingDelegate implements ToolCallback {

        private final String inputSchema;
        private Map<String, Object> capturedContext;
        private String capturedInput;
        private RuntimeException failure;
        private Environment boundEnvironment;

        private ContextCapturingDelegate(String inputSchema) {
            this.inputSchema = inputSchema;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("createMcpServer")
                .description("Create a new MCP server.")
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
            capturedContext = toolContext == null ? null : toolContext.getContext();
            boundEnvironment = EnvironmentContext.fetchCurrentEnvironment();

            if (failure != null) {
                throw failure;
            }

            return "done";
        }
    }
}
