/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.error.ExecutionError;
import java.util.List;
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
        "Request failed: Authorization: Bearer hidden-sample-words"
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
