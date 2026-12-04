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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.jobrunr.scheduling.JobScheduler;
import org.jobrunr.scheduling.RecurringJobBuilder;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class JobRunrStripeUsageReportSchedulerTest {

    private final JobScheduler jobScheduler = mock(JobScheduler.class);

    @Test
    void testBillingEnabledRegistersTheStripeUsageReport() {
        JobRunrStripeUsageReportScheduler jobRunrStripeUsageReportScheduler = new JobRunrStripeUsageReportScheduler(
            true, jobScheduler);

        jobRunrStripeUsageReportScheduler.scheduleStripeUsageReport();

        verify(jobScheduler).createRecurrently(any(RecurringJobBuilder.class));
        verify(jobScheduler, never()).deleteRecurringJob(any());
    }

    @Test
    void testBillingDisabledDeletesAStoredStripeUsageReport() {
        JobRunrStripeUsageReportScheduler jobRunrStripeUsageReportScheduler = new JobRunrStripeUsageReportScheduler(
            false, jobScheduler);

        jobRunrStripeUsageReportScheduler.scheduleStripeUsageReport();

        verify(jobScheduler).deleteRecurringJob(JobRunrStripeUsageReportScheduler.STRIPE_USAGE_REPORT);
        verify(jobScheduler, never()).createRecurrently(any(RecurringJobBuilder.class));
    }
}
