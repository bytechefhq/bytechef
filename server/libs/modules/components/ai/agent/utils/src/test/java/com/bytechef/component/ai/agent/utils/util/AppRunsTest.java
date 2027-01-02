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

package com.bytechef.component.ai.agent.utils.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.component.ai.agent.utils.util.AppRuns.Origin;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AppRunsTest {

    private static final long JOB_ID = 5L;

    private final ActionContextAware actionContextAware = mock(ActionContextAware.class);
    private final JobService jobService = mock(JobService.class);

    @BeforeEach
    void beforeEach() {
        when(actionContextAware.getJobId()).thenReturn(JOB_ID);
    }

    @Test
    void testAJobThatCarriesTheMarkIsAnAppRun() {
        givenJobMetadata(Map.of("startedFromApp", true));

        assertThat(AppRuns.getOrigin(actionContextAware, jobService)).isEqualTo(Origin.APP);
    }

    @Test
    void testAJobWithoutTheMarkIsAnotherRun() {
        givenJobMetadata(Map.of());

        assertThat(AppRuns.getOrigin(actionContextAware, jobService)).isEqualTo(Origin.OTHER);
    }

    @Test
    void testAJobWhoseMarkIsFalseIsAnotherRun() {
        givenJobMetadata(Map.of("startedFromApp", false));

        assertThat(AppRuns.getOrigin(actionContextAware, jobService)).isEqualTo(Origin.OTHER);
    }

    @Test
    void testAContextWithoutAJobIsAnotherRun() {
        when(actionContextAware.getJobId()).thenReturn(null);

        assertThat(AppRuns.getOrigin(actionContextAware, jobService)).isEqualTo(Origin.OTHER);

        verifyNoInteractions(jobService);
    }

    @Test
    void testAnEditorRunIsAnotherRun() {
        when(actionContextAware.isEditorEnvironment()).thenReturn(true);

        assertThat(AppRuns.getOrigin(actionContextAware, jobService)).isEqualTo(Origin.OTHER);

        verifyNoInteractions(jobService);
    }

    @Test
    void testAJobThatCannotBeFoundIsUnknown() {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertThat(AppRuns.getOrigin(actionContextAware, jobService)).isEqualTo(Origin.UNKNOWN);
    }

    @Test
    void testAFailedJobLookupIsUnknown() {
        when(jobService.fetchJob(JOB_ID)).thenThrow(new IllegalStateException("Connection pool exhausted"));

        assertThat(AppRuns.getOrigin(actionContextAware, jobService)).isEqualTo(Origin.UNKNOWN);
    }

    private void givenJobMetadata(Map<String, ?> metadata) {
        Job job = new Job();

        job.setMetadata(metadata);

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));
    }
}
