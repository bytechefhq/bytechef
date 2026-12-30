/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.workflow.execution.job.AppEventDispatchJob;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchService;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestService;
import com.bytechef.tenant.service.TenantService;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppEventDispatchJobConfigurationIntTest {

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AppEventDispatchJobConfiguration.class))
        .withBean(ApplicationProperties.class, AppEventDispatchJobConfigurationIntTest::createApplicationProperties)
        .withBean(AppEventDispatchService.class, () -> mock(AppEventDispatchService.class))
        .withBean(AppEventRequestService.class, () -> mock(AppEventRequestService.class))
        .withBean(JobFacade.class, () -> mock(JobFacade.class));

    @Test
    void testJobRunsInAnEnterpriseApplicationThatManagesTenants() {
        applicationContextRunner
            .withPropertyValues("bytechef.edition=ee")
            .withBean(TenantService.class, () -> mock(TenantService.class))
            .run(context -> assertThat(context).hasSingleBean(AppEventDispatchJob.class));
    }

    @Test
    void testJobIsLeftOutOfAnApplicationWithoutTenants() {
        applicationContextRunner
            .withPropertyValues("bytechef.edition=ee")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(AppEventDispatchJob.class);
            });
    }

    @Test
    void testJobIsLeftOutOfACommunityApplication() {
        applicationContextRunner
            .withPropertyValues("bytechef.edition=ce")
            .withBean(TenantService.class, () -> mock(TenantService.class))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(AppEventDispatchJob.class);
            });
    }

    private static ApplicationProperties createApplicationProperties() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.getEmbedded()
            .getAppEvent()
            .setIdempotencyKeyRetention(Duration.ofHours(24));

        return applicationProperties;
    }
}
