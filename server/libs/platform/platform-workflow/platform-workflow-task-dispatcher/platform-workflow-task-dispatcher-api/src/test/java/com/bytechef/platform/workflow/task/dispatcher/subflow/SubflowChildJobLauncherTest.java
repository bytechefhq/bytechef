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

package com.bytechef.platform.workflow.task.dispatcher.subflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.commons.util.IdempotencyKeys;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class SubflowChildJobLauncherTest {

    private static final String IDEMPOTENCY_KEY = "0123456789abcdef0123456789abcdef";
    private static final long PARENT_JOB_ID = 1L;

    private final ChildJobPrincipalFactory childJobPrincipalFactory = mock(ChildJobPrincipalFactory.class);

    @Test
    void testLaunchDerivesTheSeedOfTheChildJobFromTheKeyOfTheStep() {
        JobParametersDTO jobParametersDTO = launch(IDEMPOTENCY_KEY);

        assertThat(jobParametersDTO.getIdempotencySeed())
            .isNotNull()
            .isEqualTo(IdempotencyKeys.subflowSeed(IDEMPOTENCY_KEY));
    }

    @Test
    void testLaunchPassesNoSeedWhenTheStepHasNoKey() {
        JobParametersDTO jobParametersDTO = launch(null);

        assertThat(jobParametersDTO.getIdempotencySeed()).isNull();
    }

    private JobParametersDTO launch(@Nullable String idempotencyKey) {
        TaskExecution taskExecution = TaskExecution.builder()
            .id(2L)
            .idempotencyKey(idempotencyKey)
            .build();

        SubflowChildJobLauncher.launch(
            childJobPrincipalFactory, new Job(PARENT_JOB_ID), taskExecution, new Subflow("child", "newWorkflowCall"),
            Map.of());

        ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
            ArgumentCaptor.forClass(JobParametersDTO.class);

        verify(childJobPrincipalFactory).createChildJob(eq(PARENT_JOB_ID), jobParametersDTOArgumentCaptor.capture());

        return jobParametersDTOArgumentCaptor.getValue();
    }
}
