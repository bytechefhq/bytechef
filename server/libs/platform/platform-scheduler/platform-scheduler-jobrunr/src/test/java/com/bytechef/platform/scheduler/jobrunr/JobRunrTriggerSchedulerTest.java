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

package com.bytechef.platform.scheduler.jobrunr;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;

import com.bytechef.config.ApplicationProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class JobRunrTriggerSchedulerTest {

    private final JobRunrTriggerScheduler jobRunrTriggerScheduler = new JobRunrTriggerScheduler(
        new ApplicationProperties.Coordinator.Trigger.Polling(), mock(JobRunrSchedules.class));

    @ParameterizedTest
    @ValueSource(strings = {
        "0 0 9 * * *", "0 0 9 ? * MON-FRI", "0 0 9 ? * 2-6", "0 0 9 1 * MON", "0 0 9 ? * MON *"
    })
    void testValidateScheduleTriggerAcceptsWhatJobRunrRuns(String pattern) {
        assertThatCode(() -> jobRunrTriggerScheduler.validateScheduleTrigger(pattern, "Europe/Zagreb"))
            .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "0 0 9 L * ?", "0 0 9 15W * ?", "0 0 9 ? * MON#2", "0 0 9 ? * MON/2", "0 0 9 ? * MON 2099", "0 61 9 ? * *",
        "0 0 9 31 2 ?", "0 0 9 ? * MONDAY"
    })
    void testValidateScheduleTriggerRefusesWhatJobRunrCannotRun(String pattern) {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> jobRunrTriggerScheduler.validateScheduleTrigger(pattern, "UTC"));
    }

    @Test
    void testValidateScheduleTriggerRefusesAnUnknownTimezone() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> jobRunrTriggerScheduler.validateScheduleTrigger("0 0 9 * * ?", "Zagreb"))
            .withMessage("Unknown timezone 'Zagreb'");
    }
}
