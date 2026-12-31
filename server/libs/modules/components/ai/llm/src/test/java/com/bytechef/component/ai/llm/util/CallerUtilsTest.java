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

package com.bytechef.component.ai.llm.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.constant.JobInputConstants;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class CallerUtilsTest {

    private static final Map<String, Object> CALLER = Map.of("id", 7, "login", "ana@example.com");
    private static final long JOB_ID = 5;

    private final ActionContextAware context = mock(ActionContextAware.class);
    private final JobService jobService = mock(JobService.class);

    @Test
    void testCallerOfAnAppIsKnown() {
        stubJob(Map.of(JobInputConstants.CALLER_INPUT, CALLER), Map.of(MetadataConstants.STARTED_FROM_APP, true));

        assertThat(isCallerKnown(context)).isTrue();
    }

    @Test
    void testCallerWithoutAnAppIsNotKnown() {
        stubJob(Map.of(JobInputConstants.CALLER_INPUT, CALLER), Map.of());

        assertThat(isCallerKnown(context)).isFalse();
    }

    @Test
    void testAppWithoutACallerIsNotKnown() {
        stubJob(Map.of("trigger_1", CALLER), Map.of(MetadataConstants.STARTED_FROM_APP, true));

        assertThat(isCallerKnown(context)).isFalse();
    }

    @Test
    void testInputOfATriggerNamedLikeTheCallerIsNotTheCaller() {
        stubJob(
            Map.of(
                JobInputConstants.CALLER_INPUT, CALLER, JobInputConstants.TRIGGER_NAME_INPUT,
                JobInputConstants.CALLER_INPUT),
            Map.of(MetadataConstants.STARTED_FROM_APP, true));

        assertThat(isCallerKnown(context)).isFalse();
    }

    @Test
    void testCallerThatIsATextIsNotKnown() {
        stubJob(Map.of(JobInputConstants.CALLER_INPUT, "ana"), Map.of(MetadataConstants.STARTED_FROM_APP, true));

        assertThat(isCallerKnown(context)).isFalse();
    }

    @Test
    void testRunInTheEditorHasNoCaller() {
        stubJob(Map.of(JobInputConstants.CALLER_INPUT, CALLER), Map.of(MetadataConstants.STARTED_FROM_APP, true));

        when(context.isEditorEnvironment()).thenReturn(true);

        assertThat(isCallerKnown(context)).isFalse();
    }

    @Test
    void testCallerIsNotKnownWithoutAReadableJob() {
        assertThat(isCallerKnown(context)).isFalse();
        assertThat(isCallerKnown(mock(ActionContext.class))).isFalse();

        when(context.getJobId()).thenReturn(JOB_ID);
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertThat(isCallerKnown(context)).isFalse();

        when(jobService.fetchJob(JOB_ID)).thenThrow(new IllegalStateException("no database"));

        assertThat(isCallerKnown(context)).isFalse();
    }

    private boolean isCallerKnown(ActionContext actionContext) {
        return CallerUtils.isCallerKnown("dataTable", 1, "getRecords", actionContext, jobService);
    }

    private void stubJob(Map<String, Object> inputs, Map<String, Object> metadata) {
        Job job = new Job();

        job.setInputs(inputs);
        job.setMetadata(metadata);

        when(context.getJobId()).thenReturn(JOB_ID);
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }
}
