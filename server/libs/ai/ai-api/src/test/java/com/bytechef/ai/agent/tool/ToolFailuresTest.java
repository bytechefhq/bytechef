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

import ch.qos.logback.classic.Level;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.access.AccessDeniedException;

/**
 * @author Ivica Cardic
 */
@ExtendWith(OutputCaptureExtension.class)
class ToolFailuresTest {

    private static final ErrorType ERROR_TYPE = new ErrorType() {

        @Override
        public Class<?> getErrorClass() {
            return ToolFailuresTest.class;
        }

        @Override
        public int getErrorKey() {
            return 100;
        }
    };

    private static final Logger log = LoggerFactory.getLogger(ToolFailuresTest.class);

    @Test
    void testReturnsAnExecutionExceptionUnchanged() {
        ExecutionException executionException = new ExecutionException("Source does not compile", ERROR_TYPE);

        assertThat(toExecutionException(executionException)).isSameAs(executionException);
    }

    @Test
    void testReportsAccessDeniedWithoutTheDeniedMessage() {
        ExecutionException executionException = toExecutionException(
            new AccessDeniedException("Access Denied for user admin@localhost.com"));

        assertThat(executionException)
            .hasMessage("Failed to do it: not permitted, the current user lacks permission for this operation");
    }

    @Test
    void testKeepsTheMessageOfInvalidArgumentsAndMissingElements() {
        assertThat(toExecutionException(new IllegalArgumentException("Project 5 is not a code workflow")))
            .hasMessage("Failed to do it: Project 5 is not a code workflow");
        assertThat(toExecutionException(new NoSuchElementException("Project 5 not found")))
            .hasMessage("Failed to do it: Project 5 not found");
    }

    @Test
    void testReportsTheExceptionTypeInsteadOfAnInternalMessage() {
        ExecutionException executionException = toExecutionException(
            new IllegalStateException("JDBC URL=jdbc:postgresql://prod-db/secret"));

        assertThat(executionException).hasMessage("Failed to do it: IllegalStateException");
        assertThat(executionException.getErrorKey()).isEqualTo(100);
    }

    @Test
    void testLogsNoExceptionMessage(CapturedOutput capturedOutput) {
        ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) log;

        logger.setLevel(Level.DEBUG);

        toExecutionException(new IllegalStateException("Unrecognized token 'secret-token'"));
        toExecutionException(new IllegalArgumentException("Unknown type secret-token"));
        toExecutionException(new AccessDeniedException("No access to secret-token"));

        logger.setLevel(null);

        assertThat(capturedOutput.getAll())
            .contains(
                "doIt: Failed to do it", "doIt: access denied", "java.lang.IllegalStateException",
                "java.lang.IllegalArgumentException")
            .doesNotContain("secret-token");
    }

    private static ExecutionException toExecutionException(RuntimeException exception) {
        return ToolFailures.toExecutionException(log, "doIt", "Failed to do it", exception, ERROR_TYPE);
    }
}
