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

package com.bytechef.platform.coordinator.monitor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.storage.DataStorage;
import com.bytechef.platform.data.storage.domain.DataStorageScope;
import com.bytechef.tenant.service.TenantService;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
class ExecutionDataMonitorTest {

    private final DataStorage dataStorage = mock(DataStorage.class);
    private final JobService jobService = mock(JobService.class);
    private final TenantService tenantService = mock(TenantService.class);

    private final ExecutionDataMonitor executionDataMonitor = new ExecutionDataMonitor(
        dataStorage, jobService, Duration.ofDays(30), tenantService);

    @BeforeEach
    void beforeEach() {
        when(tenantService.getTenantIds()).thenReturn(List.of("public"));
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "FAILED", "STOPPED"
    })
    void testTheValuesOfARunThatEndedLongAgoAreDeleted(Job.Status status) {
        mockJob(1, status, 31);

        run("1");

        verifyDeleted("1");
    }

    @Test
    void testTheValuesOfARunThatCanStillBeRestartedAreKept() {
        mockJob(1, Job.Status.FAILED, 29);

        run("1");

        verifyKept("1");
    }

    @ParameterizedTest
    @EnumSource(value = Job.Status.class, names = {
        "CREATED", "STARTED"
    })
    void testTheValuesOfAnActiveRunAreKept(Job.Status status) {
        mockJob(1, status, 31);

        run("1");

        verifyKept("1");
    }

    @Test
    void testTheValuesOfAPausedRunAreKept() {
        Job job = mockJob(1, Job.Status.STOPPED, 31);

        job.setMetadata(Map.of(MetadataConstants.JOB_RESUME_ID, "resume"));

        run("1");

        verifyKept("1");
    }

    @Test
    void testTheValuesOfASubflowAreKeptAsLongAsTheOnesOfItsRun() {
        mockSubflowJob(1, 11);
        mockSubflowJob(2, 12);

        Job activeJob = mockJob(3, Job.Status.STARTED, 31);
        Job endedJob = mockJob(4, Job.Status.FAILED, 31);

        when(jobService.fetchTaskExecutionJob(11)).thenReturn(Optional.of(activeJob));
        when(jobService.fetchTaskExecutionJob(12)).thenReturn(Optional.of(endedJob));

        run("1", "2");

        verifyKept("1");
        verifyDeleted("2");
    }

    @Test
    void testOneFailureDoesNotStopTheOthers() {
        mockJob(1, Job.Status.FAILED, 31);
        mockJob(2, Job.Status.FAILED, 31);

        doThrow(new IllegalStateException("not available")).when(dataStorage)
            .deleteScopeData(DataStorageScope.CURRENT_EXECUTION, "1", PlatformType.AUTOMATION);

        run("1", "notAJob", "3", "2");

        verifyDeleted("2");
        verifyKept("notAJob");
        verifyKept("3");
    }

    private Job mockJob(long id, Job.Status status, int daysAgo) {
        Job job = new Job(id);

        Instant endDate = Instant.now()
            .minus(Duration.ofDays(daysAgo));

        job.setEndDate(endDate);
        job.setStatus(status);

        ReflectionTestUtils.setField(job, "lastModifiedDate", endDate);

        when(jobService.fetchJob(id)).thenReturn(Optional.of(job));

        return job;
    }

    private void mockSubflowJob(long id, long parentTaskExecutionId) {
        Job job = mockJob(id, Job.Status.FAILED, 31);

        job.setParentTaskExecutionId(parentTaskExecutionId);
    }

    private void run(String... scopeIds) {
        when(dataStorage.getScopeIds(eq(DataStorageScope.CURRENT_EXECUTION), eq(PlatformType.AUTOMATION), any()))
            .thenReturn(new LinkedHashSet<>(List.of(scopeIds)));

        executionDataMonitor.deleteExpiredExecutionData();
    }

    private void verifyDeleted(String scopeId) {
        verify(dataStorage).deleteScopeData(DataStorageScope.CURRENT_EXECUTION, scopeId, PlatformType.AUTOMATION);
    }

    private void verifyKept(String scopeId) {
        verify(dataStorage, never()).deleteScopeData(any(), eq(scopeId), any());
    }
}
