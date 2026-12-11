/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.error.ExecutionError;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class WorkflowExecutionErrorSanitizerTest {

    private static final String JWT_HEADER = "eyJ" + "hbGciOiJIUzI1NiJ9";
    private static final String JWT_PAYLOAD = "eyJ" + "zdWIiOiJoaWRkZW4tc2FtcGxlLXdvcmRzIn0";
    private static final String SECRET_VALUE = "hidden-sample-words";

    @ParameterizedTest
    @ValueSource(strings = {
        "Request failed: {\"access_token\":\"hidden-sample-words\"}",
        "Request failed: {\"password\": \"hidden-sample-words\"}",
        "Request failed: {'api_key': 'hidden-sample-words'}",
        "Request failed with clientSecret=hidden-sample-words",
        "Request failed with accessToken=hidden-sample-words",
        "Request failed with secretKey=hidden-sample-words",
        "Request failed with apiKey=hidden-sample-words",
        "Request failed with refreshToken: hidden-sample-words",
        "Request failed with \"clientSecret\" = \"hidden-sample-words\"",
        "Request failed with password=hidden-sample-words",
        "Request failed: Authorization: Bearer hidden-sample-words",
        "Request failed: Authorization: Basic hidden-sample-words",
        "Request failed: {\"body\":\"{\\\"access_token\\\":\\\"hidden-sample-words\\\"}\"}",
        "Request failed: {\"body\":\"{\\\\\\\"api_key\\\\\\\":\\\\\\\"hidden-sample-words\\\\\\\"}\"}",
        "Request failed: https://admin:hidden-sample-words@example.com/api",
        "Request failed: " + JWT_HEADER + "." + JWT_PAYLOAD + ".hidden-sample-words"
    })
    void testRemovesSecretValues(String message) {
        String reason = WorkflowExecutionErrorSanitizer.getReason(newExecutionError(message));

        assertThat(reason)
            .startsWith("Request failed")
            .doesNotContain(SECRET_VALUE);
    }

    @Test
    void testRemovesQuotedValueWithSpaces() {
        String reason = WorkflowExecutionErrorSanitizer.getReason(
            newExecutionError("Login failed: {\"password\": \"correct horse battery\"}"));

        assertThat(reason)
            .doesNotContain("correct")
            .doesNotContain("horse")
            .doesNotContain("battery");
    }

    @Test
    void testRemovesEscapedQuotedValueWithSpaces() {
        String reason = WorkflowExecutionErrorSanitizer.getReason(
            newExecutionError("Login failed: {\"body\":\"{\\\"password\\\": \\\"correct horse battery\\\"}\"}"));

        assertThat(reason)
            .startsWith("Login failed")
            .doesNotContain("correct")
            .doesNotContain("horse")
            .doesNotContain("battery");
    }

    @Test
    void testRemovesClassNames() {
        String reason = WorkflowExecutionErrorSanitizer.getReason(
            newExecutionError("Request failed in com.example.internal.ZendeskClient"));

        assertThat(reason).isEqualTo("Request failed in");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "   ", "password=hidden-sample-words"
    })
    void testFallsBackWhenNothingIsLeft(String message) {
        String reason = WorkflowExecutionErrorSanitizer.getReason(newExecutionError(message));

        assertThat(reason).isEqualTo("the run did not finish");
    }

    @Test
    void testFallsBackWithoutError() {
        assertThat(WorkflowExecutionErrorSanitizer.getReason(null)).isEqualTo("the run did not finish");
    }

    @Test
    void testFindErrorPrefersTheFailedTaskError() {
        TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
        TaskExecution taskExecution = mock(TaskExecution.class);
        ExecutionError taskError = newExecutionError("The Zendesk ticket 42 was not found");

        when(taskExecution.getError()).thenReturn(taskError);
        when(taskExecutionService.fetchLastFailedJobTaskExecution(7L)).thenReturn(Optional.of(taskExecution));

        ExecutionError error = WorkflowExecutionErrorSanitizer.findError(
            taskExecutionService, 7L, newExecutionError("Job failed"));

        assertThat(error).isSameAs(taskError);
    }

    @Test
    void testFindErrorFallsBackToTheJobError() {
        TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
        ExecutionError jobError = newExecutionError("Job failed");

        when(taskExecutionService.fetchLastFailedJobTaskExecution(7L)).thenReturn(Optional.empty());

        ExecutionError error = WorkflowExecutionErrorSanitizer.findError(taskExecutionService, 7L, jobError);

        assertThat(error).isSameAs(jobError);
    }

    @Test
    void testKeepsPlainReason() {
        String reason = WorkflowExecutionErrorSanitizer.getReason(
            newExecutionError("The Zendesk ticket 42 was not found"));

        assertThat(reason).isEqualTo("The Zendesk ticket 42 was not found");
    }

    @Test
    @Timeout(5)
    void testScanStaysBoundedOnLongInput() {
        String message = "accessToken" + "a".repeat(5000) + " token" + "_".repeat(5000);

        String reason = WorkflowExecutionErrorSanitizer.getReason(newExecutionError(message));

        assertThat(reason.length()).isLessThanOrEqualTo(300);
    }

    private static ExecutionError newExecutionError(String message) {
        return new ExecutionError(message, List.of());
    }
}
