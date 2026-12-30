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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClient.CallResponseSpec;
import org.springframework.ai.chat.client.ChatClient.ChatClientRequestSpec;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ProjectWorkflowAgentToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testCallReturnsResultWhenSubagentSucceeds() {
        String synthesised = "{\"label\":\"daily report\",\"tasks\":[]}";

        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        stubToolContext(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn(synthesised);

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(chatModel -> chatClient, null);

        String result = callback.call("{\"request\":\"build a daily report workflow\"}");

        assertThat(result).isEqualTo(synthesised);
    }

    @Test
    void testCallReturnsErrorWhenRequestIsBlank() {
        ProjectWorkflowAgentToolCallback callback =
            new ProjectWorkflowAgentToolCallback(chatModel -> mock(ChatClient.class), null);

        String result = callback.call("{\"request\":\"   \"}");

        assertThat(result)
            .contains("error")
            .containsIgnoringCase("request is required");
    }

    @Test
    void testCallReturnsErrorOnInvalidJson() {
        ProjectWorkflowAgentToolCallback callback =
            new ProjectWorkflowAgentToolCallback(chatModel -> mock(ChatClient.class), null);

        String result = callback.call("not-json");

        assertThat(result)
            .contains("error")
            .contains("Invalid input: not valid JSON");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailuresAreLoggedWithoutTheRequest(CapturedOutput capturedOutput) {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        stubToolContext(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn(null);

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(chatModel -> chatClient, null);

        callback.call("{\"request\":\"Mail jane.doe@example.com\"}");
        callback.call("{\"request\": jane.doe@example.com");

        assertThat(capturedOutput.getAll()).contains("for a request of 25 characters")
            .contains("rejected malformed tool input of 32 characters")
            .doesNotContain("jane");
    }

    @Test
    void testCallReturnsToolErrorWhenSubagentReturnsNull() throws Exception {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        stubToolContext(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn(null);

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(chatModel -> chatClient, null);

        String result = callback.call("{\"request\":\"any\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).containsIgnoringCase("returned null");
    }

    @Test
    void testCallReturnsToolErrorWhenSubagentThrows() throws Exception {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        stubToolContext(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenThrow(new RuntimeException("project facade unavailable"));

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(chatModel -> chatClient, null);

        String result = callback.call("{\"request\":\"any\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText())
                .as("payload must surface tool name")
                .contains("buildWorkflow failed")
                .as("payload must NOT leak the exception getMessage()")
                .doesNotContain("project facade unavailable");
    }

    @Test
    void testCallForwardsParentToolContextToSubagent() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        stubToolContext(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn("ok");

        Map<String, Object> parentContextMap = Map.of("workspaceId", 11L, "userId", 42L);

        ToolContext parentToolContext = new ToolContext(parentContextMap);

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(chatModel -> chatClient, null);

        callback.call("{\"request\":\"any\"}", parentToolContext);

        ArgumentCaptor<Map<String, Object>> contextCaptor = ArgumentCaptor.captor();

        verify(requestSpec).toolContext(contextCaptor.capture());

        assertThat(contextCaptor.getValue())
            .containsAllEntriesOf(parentContextMap)
            .containsKey("bytechef.workflowEditor.persistedWorkflows");
    }

    @Test
    void testCallForwardsEmptyMapWhenParentToolContextIsNull() {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        stubToolContext(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenReturn("ok");

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(chatModel -> chatClient, null);

        callback.call("{\"request\":\"any\"}", null);

        ArgumentCaptor<Map<String, Object>> contextCaptor = ArgumentCaptor.captor();

        verify(requestSpec).toolContext(contextCaptor.capture());

        assertThat(contextCaptor.getValue())
            .containsOnlyKeys("bytechef.workflowEditor.persistedWorkflows");
    }

    @Test
    void testToolDefinitionExposesProjectWorkflowAgentNameAndRequestSchema() {
        ProjectWorkflowAgentToolCallback callback =
            new ProjectWorkflowAgentToolCallback(chatModel -> mock(ChatClient.class), null);

        assertThat(callback.getToolDefinition()
            .name()).isEqualTo("buildWorkflow");
        assertThat(callback.getToolDefinition()
            .inputSchema()).contains("\"request\"");
    }

    private static Stream<Arguments> upstreamFailures() {
        return Stream.of(
            Arguments.of(WebClientResponseException.create(400, "Bad Request", null, null, null)),
            Arguments.of(WebClientResponseException.create(503, "Service Unavailable", null, null, null)),
            Arguments.of(new RuntimeException(new IOException("connection reset"))),
            Arguments.of(new RuntimeException(new TimeoutException("upstream timeout"))),
            Arguments.of(new NullPointerException("malformed response")));
    }

    @ParameterizedTest
    @MethodSource("upstreamFailures")
    void testCallSurfacesAllRuntimeExceptionTypesAsToolError(RuntimeException upstreamException) throws Exception {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        stubToolContext(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
        when(responseSpec.content()).thenThrow(upstreamException);

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(chatModel -> chatClient, null);

        String result = callback.call("{\"request\":\"any\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("buildWorkflow failed");
    }

    @Test
    void testCallReportsThatTheSavedWorkflowPassedValidation() {
        ChatClient chatClient = savingChatClient("built");

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
            chatModel -> chatClient, null, mock(PersistedWorkflowChecker.class));

        String result = callback.call("{\"request\":\"build it\"}");

        assertThat(result).contains("[WORKFLOW CHECK] The saved workflow passed the editor's validation.");
        verify(chatClient, times(1)).prompt(anyString());
    }

    @Test
    void testCallSendsTheSpecialistBackOnceToFixErrorsAndReportsWhatRemains() {
        ChatClient chatClient = savingChatClient("built");

        PersistedWorkflowChecker.Issue brokenReference = new PersistedWorkflowChecker.Issue(
            "createRecords_1", "Property 'getEmail_1.subject' does not exist", false);

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.check("wf-1")).thenReturn(List.of(brokenReference), List.of(brokenReference));

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
            chatModel -> chatClient, null, persistedWorkflowChecker);

        String result = callback.call("{\"request\":\"build it\"}");

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);

        verify(chatClient, times(2)).prompt(promptCaptor.capture());

        assertThat(promptCaptor.getAllValues()
            .getLast()).contains("workflowId=wf-1", "createRecords_1: Property 'getEmail_1.subject' does not exist");
        assertThat(result).contains(
            "still has errors the editor will show", "- createRecords_1: Property 'getEmail_1.subject' does not exist");
    }

    @Test
    void testFixRequestAsksForCheckWorkflowNotValidateWorkflow() {
        ChatClient chatClient = savingChatClient("built");

        PersistedWorkflowChecker.Issue brokenReference = new PersistedWorkflowChecker.Issue(
            "createRecords_1", "Property 'getEmail_1.subject' does not exist", false);

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.check("wf-1")).thenReturn(List.of(brokenReference), List.of(brokenReference));

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
            chatModel -> chatClient, null, persistedWorkflowChecker);

        callback.call("{\"request\":\"build it\"}");

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);

        verify(chatClient, times(2)).prompt(promptCaptor.capture());

        assertThat(promptCaptor.getAllValues()
            .getLast())
                .contains(
                    "with operations for wrong parameters, tasks or cluster elements and the complete definition for " +
                        "anything else")
                .contains("then call checkWorkflow with the workflow id to confirm no error is left.")
                .doesNotContain("validateWorkflow");
    }

    @Test
    void testCallKeepsTheSavedWorkflowWhenTheFixAttemptFails() {
        ChatClient chatClient = savingChatClient("built", new IllegalStateException("model timed out"));

        PersistedWorkflowChecker.Issue brokenReference = new PersistedWorkflowChecker.Issue(
            "createRecords_1", "Property 'getEmail_1.subject' does not exist", false);

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.check("wf-1")).thenReturn(List.of(brokenReference), List.of(brokenReference));

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
            chatModel -> chatClient, null, persistedWorkflowChecker);

        String result = callback.call("{\"request\":\"build it\"}");

        verify(chatClient, times(2)).prompt(anyString());

        assertThat(result).startsWith("built")
            .contains("workflowId=\"wf-1\"")
            .contains("[WORKFLOW CHECK]", "- createRecords_1: Property 'getEmail_1.subject' does not exist")
            .contains("An automatic attempt to fix these errors failed")
            .doesNotContain("\"error\"");
    }

    @Test
    void testCallAsksForConnectionsWithoutSendingTheSpecialistBack() {
        ChatClient chatClient = savingChatClient("built");

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.check("wf-1")).thenReturn(
            List.of(new PersistedWorkflowChecker.Issue("searchEmail_1", "Missing required connection: Gmail", true)));

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
            chatModel -> chatClient, null, persistedWorkflowChecker);

        String result = callback.call("{\"request\":\"build it\"}");

        verify(chatClient, times(1)).prompt(anyString());

        assertThat(result).contains(
            "The saved workflow is valid apart from", "- searchEmail_1: Missing required connection: Gmail");
    }

    @Test
    void testCallNamesTheWarningsOfAWorkflowWithoutErrors() {
        ChatClient chatClient = savingChatClient("built");

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.checkWarnings("wf-1")).thenReturn(
            List.of(
                new PersistedWorkflowChecker.Issue(
                    "send_1", "Property 'javascript_1.quote' might not exist in the output of 'script/v1/javascript'",
                    false)));

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
            chatModel -> chatClient, null, persistedWorkflowChecker);

        String result = callback.call("{\"request\":\"build it\"}");

        verify(chatClient, times(1)).prompt(anyString());

        assertThat(result).contains(
            "[WORKFLOW CHECK] The saved workflow has no errors.", "saveWorkflowNodeSampleOutput",
            "- send_1: Property 'javascript_1.quote' might not exist in the output of 'script/v1/javascript'")
            .doesNotContain("passed the editor's validation");
    }

    @Test
    void testCallNamesTheWarningsAfterTheStepsOnlyTheUserCanDo() {
        ChatClient chatClient = savingChatClient("built");

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.check("wf-1")).thenReturn(
            List.of(new PersistedWorkflowChecker.Issue("send_1", "Missing required connection: Email", true)));
        when(persistedWorkflowChecker.checkWarnings("wf-1")).thenReturn(
            List.of(
                new PersistedWorkflowChecker.Issue("send_1", "Property 'javascript_1.date' might not exist", false)));

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
            chatModel -> chatClient, null, persistedWorkflowChecker);

        String result = callback.call("{\"request\":\"build it\"}");

        assertThat(result).contains(
            "- send_1: Missing required connection: Email", "The editor also shows these warnings",
            "- send_1: Property 'javascript_1.date' might not exist");
    }

    @Test
    void testCallKeepsTheResultWhenValidationFails() {
        ChatClient chatClient = savingChatClient("built");

        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.check("wf-1")).thenThrow(new IllegalStateException("validator down"));

        ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
            chatModel -> chatClient, null, persistedWorkflowChecker);

        String result = callback.call("{\"request\":\"build it\"}");

        assertThat(result).startsWith("built")
            .doesNotContain("[WORKFLOW CHECK]");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testFailuresAfterTheSaveAreLoggedWithoutTheirMessages(CapturedOutput capturedOutput) {
        PersistedWorkflowChecker.Issue issue = new PersistedWorkflowChecker.Issue("http_1", "broken", false);
        PersistedWorkflowChecker persistedWorkflowChecker = mock(PersistedWorkflowChecker.class);

        when(persistedWorkflowChecker.check("wf-1")).thenReturn(List.of(issue), List.of(issue))
            .thenThrow(new IllegalStateException("check quotes hidden-value"));
        when(persistedWorkflowChecker.checkWarnings("wf-1"))
            .thenThrow(new IllegalStateException("warnings quote hidden-value"));

        for (int index = 0; index < 2; index++) {
            ChatClient chatClient = savingChatClient("built", new IllegalStateException("fix quotes hidden-value"));

            ProjectWorkflowAgentToolCallback callback = new ProjectWorkflowAgentToolCallback(
                chatModel -> chatClient, null, persistedWorkflowChecker);

            callback.call("{\"request\":\"build it\"}");
        }

        assertThat(capturedOutput.getAll()).contains("The attempt to fix the errors in the workflow wf-1")
            .contains("Could not validate the workflow wf-1")
            .contains("Could not read the warnings of the workflow wf-1")
            .contains("java.lang.IllegalStateException")
            .doesNotContain("hidden-value");
    }

    private static ChatClient savingChatClient(String reply) {
        return savingChatClient(reply, null);
    }

    @SuppressWarnings("unchecked")
    private static ChatClient savingChatClient(String reply, @Nullable RuntimeException fixAttemptFailure) {
        ChatClient chatClient = mock(ChatClient.class);
        ChatClientRequestSpec requestSpec = mock(ChatClientRequestSpec.class);
        CallResponseSpec responseSpec = mock(CallResponseSpec.class);

        when(chatClient.prompt(anyString())).thenReturn(requestSpec);
        when(requestSpec.toolContext(anyMap())).thenAnswer(invocation -> {
            Map<String, Object> context = invocation.getArgument(0);

            List<Map<String, Object>> captures =
                (List<Map<String, Object>>) context.get("bytechef.workflowEditor.persistedWorkflows");

            if (captures.isEmpty()) {
                captures.add(
                    Map.of(
                        "created", true, "name", "Invoices", "projectId", 1L, "projectWorkflowId", 2L, "workflowId",
                        "wf-1"));
            }

            return requestSpec;
        });
        when(requestSpec.call()).thenReturn(responseSpec);

        if (fixAttemptFailure == null) {
            when(responseSpec.content()).thenReturn(reply);
        } else {
            when(responseSpec.content()).thenReturn(reply)
                .thenThrow(fixAttemptFailure);
        }

        return chatClient;
    }

    private static void stubToolContext(ChatClientRequestSpec requestSpec) {
        when(requestSpec.toolContext(anyMap())).thenReturn(requestSpec);
    }
}
