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

import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.DATA_SYNC_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class SetDataSyncTriggerToolCallbackTest {

    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final SetDataSyncTriggerToolCallback toolCallback = new SetDataSyncTriggerToolCallback(dataSyncFacade);

    @Test
    void testCallSchedulesInUtcByDefault() {
        toolCallback.call(
            "{\"dataSyncId\": 42, \"triggerType\": \"SCHEDULE\", \"expression\": \" 0 9 ?  * MON-FRI\"}");

        verify(dataSyncFacade).updateDataSyncTrigger(
            DATA_SYNC_ID, TriggerType.SCHEDULE, Map.of("expression", "0 9 ? * MON-FRI", "timezone", "UTC"));
    }

    @Test
    void testCallKeepsTheGivenTimezone() {
        toolCallback.call(
            "{\"dataSyncId\": 42, \"triggerType\": \"SCHEDULE\", \"expression\": \"0 9 * * ?\", " +
                "\"timezone\": \"Europe/Zagreb\"}");

        verify(dataSyncFacade).updateDataSyncTrigger(
            DATA_SYNC_ID, TriggerType.SCHEDULE, Map.of("expression", "0 9 * * ?", "timezone", "Europe/Zagreb"));
    }

    @Test
    void testCallSetsTheManualTriggerWithoutParameters() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"triggerType\": \"MANUAL\"}")).contains("MANUAL");

        verify(dataSyncFacade).updateDataSyncTrigger(DATA_SYNC_ID, TriggerType.MANUAL, Map.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "0 9 * * *", "0 9 * * 1-5", "61 9 ? * *", "0 9 31 2 ?"
    })
    void testCallRefusesAScheduleTheSchedulerRejects(String expression) {
        assertThat(toolCallback.call(schedule(expression))).contains("error", expression);

        verifyNoInteractions(dataSyncFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "0 9 ? * 1-5", "0 9 ? * MON,3", "0 9 ? * 1"
    })
    void testCallRefusesNumbersAsDaysOfTheWeek(String expression) {
        assertThat(toolCallback.call(schedule(expression))).contains("error", "MON-FRI", "1 = Sunday");

        verifyNoInteractions(dataSyncFacade);
    }

    @Test
    void testCallRefusesAnInvalidSchedule() {
        assertThat(toolCallback.call("{\"dataSyncId\": 42, \"triggerType\": \"SCHEDULE\"}"))
            .contains("expression is required");
        assertThat(
            toolCallback.call(
                "{\"dataSyncId\": 42, \"triggerType\": \"SCHEDULE\", \"expression\": \"0 0 9 * * ?\"}"))
                    .contains("five fields");
        assertThat(
            toolCallback.call(
                "{\"dataSyncId\": 42, \"triggerType\": \"SCHEDULE\", \"expression\": \"0 9 * * ?\", " +
                    "\"timezone\": \"Zagreb\"}"))
                        .contains("Unknown timezone 'Zagreb'");

        verifyNoInteractions(dataSyncFacade);
    }

    private static String schedule(String expression) {
        return "{\"dataSyncId\": 42, \"triggerType\": \"SCHEDULE\", \"expression\": \"%s\"}".formatted(expression);
    }
}
