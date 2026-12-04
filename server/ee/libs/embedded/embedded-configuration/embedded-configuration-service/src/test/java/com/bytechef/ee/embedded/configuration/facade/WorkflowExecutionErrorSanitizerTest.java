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

    private static final String SECRET_VALUE = "s3cr3tValue";

    @ParameterizedTest
    @ValueSource(strings = {
        "Request failed: {\"access_token\":\"s3cr3tValue\"}",
        "Request failed: {\"password\": \"s3cr3tValue\"}",
        "Request failed: {'api_key': 's3cr3tValue'}",
        "Request failed with clientSecret=s3cr3tValue",
        "Request failed with accessToken=s3cr3tValue",
        "Request failed with secretKey=s3cr3tValue",
        "Request failed with apiKey=s3cr3tValue",
        "Request failed with refreshToken: s3cr3tValue",
        "Request failed with \"clientSecret\" = \"s3cr3tValue\"",
        "Request failed with password=s3cr3tValue",
        "Request failed: Authorization: Bearer s3cr3tValue"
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
