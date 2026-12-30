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

package com.bytechef.automation.datasync.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.datasync.exception.DataSyncErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.NoSuchElementException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationDeniedException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class AbstractDataSyncToolCallbackTest {

    @Test
    void testCallTellsADeniedUserFromADeniedConnection() {
        assertThat(
            call(() -> {
                throw new AuthorizationDeniedException("Access Denied", new AuthorizationDecision(false));
            })).contains("testTool", "permission");
        assertThat(
            call(() -> {
                throw new AccessDeniedException("Connection 17 cannot be used by Data Sync 42");
            })).contains("Connection 17 cannot be used by Data Sync 42");
    }

    @Test
    void testCallDoesNotBlameTheInputForAJsonErrorOfTheOperation() {
        assertThat(call(() -> new JsonMapper().readTree("{")))
            .contains("testTool failed")
            .doesNotContain("Invalid input");
    }

    @Test
    void testCallSaysTheOperationFinishedWhenItsResultCannotBeWritten() {
        assertThat(call(UnwritableResult::new))
            .contains("testTool finished", "before calling it again")
            .doesNotContain("Invalid input");
    }

    @Test
    void testCallNamesTheToolWhenAnExceptionHasNoMessageOfItsOwn() {
        assertThat(
            call(() -> {
                throw new ConfigurationException(
                    new IllegalStateException("password=secret"), DataSyncErrorType.SOURCE_MISSING);
            })).contains("testTool failed (ConfigurationException)")
                .doesNotContain("secret");
    }

    @Test
    void testCallPassesOnWhatWasNotFound() {
        assertThat(
            call(() -> {
                throw new NoSuchElementException("Project 99 not found");
            })).contains("Project 99 not found");
    }

    @Test
    void testCallRefusesAnUnknownField() {
        TestToolCallback toolCallback = new TestToolCallback(() -> "done");

        assertThat(toolCallback.call("{\"id\": 1, \"connectionID\": 5}")).contains("error", "connectionID");
    }

    @Test
    void testFailedCallLogsNoExceptionMessage(CapturedOutput capturedOutput) {
        call(() -> {
            throw new NoSuchElementException("Component secret-token not found");
        });
        call(UnwritableResult::new);

        assertThat(capturedOutput.getAll())
            .contains("testTool failed", "testTool finished, but its result could not be written")
            .doesNotContain("secret-token", "broken");
    }

    private static String call(Supplier<Object> operation) {
        TestToolCallback toolCallback = new TestToolCallback(operation);

        return toolCallback.call("{\"id\": 1}");
    }

    private static class TestToolCallback extends AbstractDataSyncToolCallback<TestInput> {

        private final Supplier<Object> operation;

        private TestToolCallback(Supplier<Object> operation) {
            super("testTool", "Test tool", "{}", TestInput.class);

            this.operation = operation;
        }

        @Override
        protected Object execute(TestInput input, @Nullable ToolContext toolContext) {
            return operation.get();
        }
    }

    record TestInput(@Nullable Long id) {
    }

    public static class UnwritableResult {

        public String getValue() {
            throw new IllegalStateException("broken");
        }
    }
}
