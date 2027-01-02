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

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.workflow.execution.job.TriggerDeliveryJob;
import com.bytechef.platform.workflow.execution.service.TriggerDeliveryService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.tenant.service.TenantService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration
@ConditionalOnBean({
    JobFacade.class, TenantService.class, TriggerDeliveryService.class
})
public class TriggerDeliveryJobConfiguration {

    @Bean
    TriggerDeliveryJob triggerDeliveryJob(
        ApplicationProperties applicationProperties, JobFacade jobFacade, JobService jobService,
        TenantService tenantService, TriggerDeliveryService triggerDeliveryService,
        TriggerExecutionService triggerExecutionService) {

        return new TriggerDeliveryJob(
            applicationProperties, jobFacade, jobService, tenantService, triggerDeliveryService,
            triggerExecutionService);
    }
}
