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

package com.bytechef.component.datastream.action.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.step.StepExecution;

/**
 * @author Ivica Cardic
 */
class DataStreamStreamActionDefinitionTest {

    @Test
    void testToOutputReportsRecordCounts() {
        LocalDateTime startTime = LocalDateTime.of(2026, 12, 16, 7, 0);
        LocalDateTime endTime = startTime.plusSeconds(2);

        StepExecution stepExecution = mock(StepExecution.class);

        when(stepExecution.getReadCount()).thenReturn(5L);
        when(stepExecution.getWriteCount()).thenReturn(3L);

        JobExecution jobExecution = mock(JobExecution.class);

        when(jobExecution.getEndTime()).thenReturn(endTime);
        when(jobExecution.getStartTime()).thenReturn(startTime);
        when(jobExecution.getStatus()).thenReturn(BatchStatus.COMPLETED);
        when(jobExecution.getStepExecutions()).thenReturn(List.of(stepExecution));

        Map<String, Object> output = DataStreamStreamActionDefinition.toOutput(jobExecution);

        assertThat(output).containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "endTime", endTime, "recordsRead", 5L, "recordsWritten", 3L, "startTime", startTime, "status",
                BatchStatus.COMPLETED));
    }
}
