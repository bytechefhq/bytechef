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

package com.bytechef.ai.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class ToolErrorsTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testToolErrorReturnsJsonObjectWithErrorField() throws Exception {
        String result = ToolErrors.toolError("something went wrong");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.get("error")
            .asText()).isEqualTo("something went wrong");
    }

    @Test
    void testToolErrorReturnsConstantFallbackWhenSerializationFails() throws Exception {
        JsonMapper failing = mock(JsonMapper.class);

        when(failing.writeValueAsString(org.mockito.ArgumentMatchers.any()))
            .thenThrow(new JacksonException("boom") {
                private static final long serialVersionUID = 1L;
            });

        JsonUtils.setObjectMapper(failing);

        try {
            String result = ToolErrors.toolError("any message");

            assertThat(result).isEqualTo("{\"error\":\"serialization failure\"}");
        } finally {
            JsonUtils.setObjectMapper(
                JsonMapper.builder()
                    .build());
        }
    }

    @Test
    void testRuntimeFailureReturnsTypedErrorWithToolNameAndExceptionClass() throws Exception {
        IllegalStateException exception = new IllegalStateException(
            "JDBC URL=jdbc:postgresql://prod-db/secret near table ai_hub_memory");

        String result = ToolErrors.runtimeFailure(
            ToolErrorsTest.class, "doSomething", exception);

        JsonNode node = jsonMapper.readTree(result);
        String message = node.get("error")
            .asText();

        assertThat(message).contains("doSomething");
        assertThat(message).contains("IllegalStateException");
        // Pinning the hardening contract: the LLM/chat-transcript-visible payload must NEVER include the
        // exception's getMessage(). Underlying messages from JDBC, Spring AI, and HttpClient routinely contain
        // JDBC URLs, table/column names, and stack-trace fragments; surfacing them to the chat would leak
        // internals to end users. A regression that re-adds exception.getMessage() flips this assertion.
        assertThat(message)
            .as("runtime-failure payload must not leak the exception's getMessage() text")
            .doesNotContain("jdbc:postgresql")
            .doesNotContain("ai_hub_memory")
            .doesNotContain("secret");
    }

    @Test
    void testRuntimeFailureLogsNoExceptionMessage(CapturedOutput capturedOutput) {
        IllegalStateException exception = new IllegalStateException(
            "Cannot save secret-token", new IllegalArgumentException("Unrecognized token 'secret-token'"));

        exception.addSuppressed(new IllegalStateException("Cannot close secret-token"));

        ToolErrors.runtimeFailure(ToolErrorsTest.class, "updateAiAgent", exception);
        ToolErrors.runtimeFailure(jsonMapper, ToolErrorsTest.class, "updateAiAgent", exception);

        assertThat(capturedOutput.getAll())
            .contains(
                "updateAiAgent failed", "java.lang.IllegalStateException", "java.lang.IllegalArgumentException",
                "testRuntimeFailureLogsNoExceptionMessage")
            .doesNotContain("secret-token");
    }

    @Test
    void testRuntimeFailureSaysASubAgentStoppedAtItsToolCallLimit() throws Exception {
        String result = ToolErrors.runtimeFailure(
            ToolErrorsTest.class, "buildWorkflow", new SubAgentToolCallLimitException());

        JsonNode node = jsonMapper.readTree(result);
        String message = node.get("error")
            .asText();

        assertThat(message).contains(
            "buildWorkflow stopped before it finished", "tool call limit", "before you tell the user");
    }

    @Test
    void testRuntimeFailureFollowsExpectedShape() throws Exception {
        RuntimeException exception = new RuntimeException("oops");

        String result = ToolErrors.runtimeFailure(ToolErrorsTest.class, "myTool", exception);

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error"))
            .as("response must always have an 'error' field for the LLM to parse")
            .isTrue();
        assertThat(node.size())
            .as("response must contain only the 'error' field")
            .isEqualTo(1);
    }

    @Test
    void testInvalidInputDoesNotEchoTheParserTextForMalformedJson() {
        JacksonException exception = readFailure("{\"connectionId\": \"secret-token", LookupInput.class);

        assertThat(errorOf(ToolErrors.invalidInput(exception)))
            .isEqualTo("Invalid input: not valid JSON");
    }

    @Test
    void testInvalidInputNamesTheMismatchedField() {
        JacksonException exception = readFailure(
            "{\"connectionId\": \"secret-token\", \"items\": [1]}", LookupInput.class);

        assertThat(errorOf(ToolErrors.invalidInput(exception)))
            .isEqualTo("Invalid input: unexpected value for 'connectionId'");
    }

    @Test
    void testInvalidInputNamesANestedIndexedField() {
        JacksonException exception = readFailure("{\"items\": [1, \"secret-token\"]}", LookupInput.class);

        assertThat(errorOf(ToolErrors.invalidInput(exception)))
            .isEqualTo("Invalid input: unexpected value for 'items[1]'");
    }

    @Test
    void testInvalidInputOmitsAFieldNameThatIsNotAPlainIdentifier() {
        JacksonException exception = readFailure("{\"secret token\": \"x\"}", NumberMap.class);

        assertThat(errorOf(ToolErrors.invalidInput(exception)))
            .isEqualTo("Invalid input: does not match the input schema");
    }

    private JacksonException readFailure(String json, Class<?> type) {
        try {
            jsonMapper.readValue(json, type);
        } catch (JacksonException exception) {
            return exception;
        }

        throw new AssertionError("Expected " + json + " to fail");
    }

    private String errorOf(String result) {
        JsonNode node = jsonMapper.readTree(result);

        JsonNode errorNode = node.get("error");

        return errorNode.asString();
    }

    record LookupInput(Long connectionId, List<Integer> items) {
    }

    static class NumberMap extends HashMap<String, Integer> {

        private static final long serialVersionUID = 1L;
    }
}
