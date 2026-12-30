/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.config;

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.workflow.execution.job.AppEventDispatchJob;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventDispatchService;
import com.bytechef.ee.embedded.workflow.execution.service.AppEventRequestService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.service.TenantService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@AutoConfiguration
@ConditionalOnBean(TenantService.class)
@ConditionalOnEEVersion
public class AppEventDispatchJobConfiguration {

    @Bean
    AppEventDispatchJob appEventDispatchJob(
        AppEventDispatchService appEventDispatchService, AppEventRequestService appEventRequestService,
        ApplicationProperties applicationProperties, JobFacade jobFacade, TenantService tenantService) {

        return new AppEventDispatchJob(
            appEventDispatchService, appEventRequestService, applicationProperties, jobFacade, tenantService);
    }
}
