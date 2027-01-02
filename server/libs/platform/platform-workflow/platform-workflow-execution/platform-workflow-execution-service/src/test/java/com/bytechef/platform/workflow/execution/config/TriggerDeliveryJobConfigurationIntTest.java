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

package com.bytechef.platform.workflow.execution.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.workflow.execution.job.TriggerDeliveryJob;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.tenant.service.TenantService;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @author Ivica Cardic
 */
class TriggerDeliveryJobConfigurationIntTest {

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(TriggerDeliveryJobConfiguration.class))
        .withBean(JobService.class, () -> mock(JobService.class))
        .withBean(TriggerExecutionService.class, () -> mock(TriggerExecutionService.class));

    @Test
    void testJobRunsInAnApplicationThatCreatesDeliveries() {
        applicationContextRunner
            .withBean(ApplicationProperties.class, () -> createApplicationProperties(Duration.ofDays(7)))
            .withBean(JobFacade.class, () -> mock(JobFacade.class))
            .withBean(TenantService.class, () -> mock(TenantService.class))
            .withBean(TriggerDeliveryService.class, () -> mock(TriggerDeliveryService.class))
            .run(context -> assertThat(context).hasSingleBean(TriggerDeliveryJob.class));
    }

    @Test
    void testJobIsLeftOutOfAnApplicationWithoutTenants() {
        applicationContextRunner
            .withBean(ApplicationProperties.class, () -> createApplicationProperties(null))
            .withBean(JobFacade.class, () -> mock(JobFacade.class))
            .withBean(TriggerDeliveryService.class, () -> mock(TriggerDeliveryService.class))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(TriggerDeliveryJob.class);
            });
    }

    @Test
    void testJobIsLeftOutOfAnApplicationThatDoesNotStoreDeliveries() {
        applicationContextRunner
            .withBean(ApplicationProperties.class, () -> createApplicationProperties(null))
            .withBean(JobFacade.class, () -> mock(JobFacade.class))
            .withBean(TenantService.class, () -> mock(TenantService.class))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(TriggerDeliveryJob.class);
            });
    }

    @Test
    void testStartupFailsWithoutRetention() {
        applicationContextRunner
            .withBean(ApplicationProperties.class, () -> createApplicationProperties(null))
            .withBean(JobFacade.class, () -> mock(JobFacade.class))
            .withBean(TenantService.class, () -> mock(TenantService.class))
            .withBean(TriggerDeliveryService.class, () -> mock(TriggerDeliveryService.class))
            .run(context -> assertThat(context).getFailure()
                .hasMessageContaining("bytechef.webhook.delivery-id-retention"));
    }

    private static ApplicationProperties createApplicationProperties(Duration deliveryIdRetention) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Webhook webhook = applicationProperties.getWebhook();

        webhook.setDeliveryIdRetention(deliveryIdRetention);

        return applicationProperties;
    }
}
