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

import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import java.net.UnknownHostException;
import java.text.ParseException;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class EnableFailuresTest {

    @Test
    void testGivesTheMessageOfAProvider() {
        assertThat(getTriggerFailureReason(new ProviderException(401, "Bad credentials"))).isEqualTo("Bad credentials");
    }

    @Test
    void testShortensALongMessageOfAProvider() {
        String reason = getTriggerFailureReason(new ProviderException(500, "a".repeat(5_000)));

        assertThat(reason).hasSize(300)
            .endsWith("...");
    }

    @Test
    void testKeepsALongConfigurationMessage() {
        String message = "Not all required connections are set: " + "slack_1, ".repeat(50);

        ConfigurationException exception = new ConfigurationException(
            message, ProjectDeploymentErrorType.WORKFLOW_CONNECTIONS_NOT_FOUND);

        assertThat(EnableFailures.getReason(exception)).isEqualTo(message);
    }

    @Test
    void testGivesTheMessageOfAnInvalidArgument() {
        assertThat(getTriggerFailureReason(new IllegalArgumentException("Unknown timezone 'Mars'")))
            .isEqualTo("Unknown timezone 'Mars'");
    }

    @Test
    void testGivesTheMessageOfAnInvalidCronExpression() {
        RuntimeException exception = new RuntimeException(
            "CronExpression '0 0 0 9 ? *' is invalid.", new ParseException("Unexpected end", 0));

        assertThat(getTriggerFailureReason(exception)).isEqualTo("CronExpression '0 0 0 9 ? *' is invalid.");
    }

    @Test
    void testNamesTheCauseOfAFailedHttpRequest() {
        RuntimeException exception = new RuntimeException(
            "Unable to execute HTTP request", new UnknownHostException("internal.example.com"));

        assertThat(getTriggerFailureReason(exception)).isEqualTo("UnknownHostException");
    }

    @Test
    void testHidesTheMessageOfAnUnexpectedFailure() {
        RuntimeException exception = new IllegalStateException("jdbc:postgresql://db:5432/app?password=value-1");

        assertThat(getTriggerFailureReason(exception)).isEqualTo("IllegalStateException");
        assertThat(EnableFailures.getReason(exception)).isEqualTo("IllegalStateException");
    }

    @Test
    void testHidesTheMessageAProviderFailureTookFromItsCause() {
        ProviderException exception = new ProviderException(new IllegalStateException("token=value-1"));

        assertThat(EnableFailures.getReason(exception)).isEqualTo("IllegalStateException");
    }

    private static String getTriggerFailureReason(RuntimeException cause) {
        return EnableFailures.getReason(
            new ExecutionException(cause, ProjectDeploymentErrorType.PROJECT_NOT_PUBLISHED));
    }
}
