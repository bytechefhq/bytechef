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

package com.bytechef.automation.ai.agent.util;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.scheduler.QuartzTriggerScheduler;
import com.bytechef.platform.scheduler.TriggerScheduler;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.quartz.Scheduler;

/**
 * @author Ivica Cardic
 */
class AiAgentScheduleUtilsTest {

    private final TriggerScheduler triggerScheduler = new QuartzTriggerScheduler(
        new ApplicationProperties.Coordinator.Trigger.Polling(), mock(Scheduler.class));

    @ParameterizedTest
    @ValueSource(
        strings = {
            "0 9 ? * MON-FRI", "30 9 * * ?", "*/15 * * * ?", "0 8 1 * ?", "0 8 L * ?", "0 8 ? * 2#1", "0 9 * * ? 2099",
            " 0  9 ? * MON "
        })
    void testValidExpressionIsAccepted(String expression) {
        assertThatCode(() -> validateSchedule(Map.of("expression", expression)))
            .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "0 0 9 ? * MON-FRI", "0 9 * * *", "0 9 ? * ?", "0 9 ? * 0", "0 25 ? * MON", "0 9 ? *", "every day"
        })
    void testInvalidExpressionIsRejected(String expression) {
        assertThatThrownBy(() -> validateSchedule(Map.of("expression", expression)))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Agent 'Support Bot' cannot be scheduled (cron expression '" + expression + "')")
            .hasNoCause()
            .hasMessageContaining("minute hour day-of-month month day-of-week")
            .hasMessageContaining("0 9 ? * MON-FRI")
            .extracting("errorKey")
            .isEqualTo(AiAgentErrorType.SCHEDULE_EXPRESSION_INVALID.getErrorKey());
    }

    @Test
    void testUnknownTimeZoneIsRejected() {
        assertThatThrownBy(
            () -> validateSchedule(Map.of("expression", "0 9 * * ?", "timezone", "Zagreb")))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("Unknown timezone 'Zagreb'")
                .hasMessageContaining("Europe/Zagreb");
    }

    @Test
    void testKnownOrUnsetTimeZoneIsAccepted() {
        assertThatCode(() -> {
            validateSchedule(Map.of("expression", "0 9 * * ?", "timezone", "Europe/Zagreb"));
            validateSchedule(Map.of("expression", "0 9 * * ?", "timezone", " "));
            validateSchedule(Map.of("prompt", "Summarize"));
        }).doesNotThrowAnyException();
    }

    @Test
    void testScheduleThatNeverRunsIsRejected() {
        assertThatThrownBy(() -> validateSchedule(Map.of("expression", "0 9 30 2 ?")))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'0 9 30 2 ?'");
    }

    private void validateSchedule(Map<String, ?> parameters) {
        AiAgentScheduleUtils.validateSchedule("Support Bot", parameters, triggerScheduler);
    }
}
