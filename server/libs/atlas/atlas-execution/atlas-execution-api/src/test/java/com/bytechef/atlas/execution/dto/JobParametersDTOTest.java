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

package com.bytechef.atlas.execution.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.execution.domain.Job;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class JobParametersDTOTest {

    private static final String SEED = "3f0e6f0a-8f5e-4f8b-9a55-0d1c2b3a4f5e";

    private final JobParametersDTO jobParametersDTO = new JobParametersDTO(
        "workflow-1", 3L, Map.of("id", 1), "Label", 4,
        List.of(new Job.Webhook("JOB_STATUS", "https://example.com/hook", new Job.Retry(1000, 30000, 5, 2))),
        Map.of("source", "test")).withIdempotencySeed(SEED);

    @Test
    void testWithIdempotencySeedChangesOnlyTheSeed() {
        JobParametersDTO changedJobParametersDTO = jobParametersDTO.withIdempotencySeed("other");

        assertThat(changedJobParametersDTO.getIdempotencySeed()).isEqualTo("other");
        assertKeepsEveryFieldExcept(changedJobParametersDTO, "idempotencySeed");
    }

    @Test
    void testWithIdempotencySeedAcceptsNull() {
        JobParametersDTO changedJobParametersDTO = jobParametersDTO.withIdempotencySeed(null);

        assertThat(changedJobParametersDTO.getIdempotencySeed()).isNull();
        assertKeepsEveryFieldExcept(changedJobParametersDTO, "idempotencySeed");
    }

    @Test
    void testWithMetadataChangesOnlyTheMetadata() {
        JobParametersDTO changedJobParametersDTO = jobParametersDTO.withMetadata(Map.of("source", "other"));

        assertThat(changedJobParametersDTO.getMetadata()).isEqualTo(Map.of("source", "other"));
        assertKeepsEveryFieldExcept(changedJobParametersDTO, "metadata");
    }

    @Test
    void testWithParentTaskExecutionIdChangesOnlyTheParentTaskExecutionId() {
        JobParametersDTO changedJobParametersDTO = jobParametersDTO.withParentTaskExecutionId(7L);

        assertThat(changedJobParametersDTO.getParentTaskExecutionId()).isEqualTo(7L);
        assertKeepsEveryFieldExcept(changedJobParametersDTO, "parentTaskExecutionId");
    }

    @Test
    void testWithWorkflowIdChangesOnlyTheWorkflowId() {
        JobParametersDTO changedJobParametersDTO = jobParametersDTO.withWorkflowId("workflow-2");

        assertThat(changedJobParametersDTO.getWorkflowId()).isEqualTo("workflow-2");
        assertKeepsEveryFieldExcept(changedJobParametersDTO, "workflowId");
    }

    @Test
    void testIdempotencySeedTakesPartInEqualsAndHashCode() {
        assertThat(jobParametersDTO.withIdempotencySeed(SEED))
            .isEqualTo(jobParametersDTO)
            .hasSameHashCodeAs(jobParametersDTO);
        assertThat(jobParametersDTO.withIdempotencySeed("other"))
            .isNotEqualTo(jobParametersDTO)
            .doesNotHaveSameHashCodeAs(jobParametersDTO);
    }

    @Test
    void testToStringLeavesOutTheIdempotencySeed() {
        assertThat(jobParametersDTO.toString()).doesNotContain(SEED);
    }

    private void assertKeepsEveryFieldExcept(JobParametersDTO changedJobParametersDTO, String changedField) {
        assertThat(changedJobParametersDTO)
            .usingRecursiveComparison()
            .ignoringFields(changedField)
            .isEqualTo(jobParametersDTO);
        assertThat(jobParametersDTO).hasNoNullFieldsOrProperties();
    }
}
