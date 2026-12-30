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

import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Plan.Enforcement.Provider;
import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.plan.provider.PlanLimitsProvider;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;

/**
 * @author Ivica Cardic
 */
@Configuration
@Import(PrincipalJobFacadeIntTestConfiguration.class)
public class RunLimitIntTestConfiguration {

    @Bean
    ApplicationProperties applicationProperties() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Plan plan = applicationProperties.getPlan();

        ApplicationProperties.Plan.Enforcement enforcement = plan.getEnforcement();

        enforcement.setProvider(Provider.LOCAL);

        return applicationProperties;
    }

    @Bean
    MutablePlanLimitsProvider planLimitsProvider() {
        return new MutablePlanLimitsProvider();
    }

    @Bean
    StartedJobRecorder startedJobRecorder() {
        return new StartedJobRecorder();
    }

    public static class MutablePlanLimitsProvider implements PlanLimitsProvider {

        private volatile PlanLimits planLimits = PlanLimits.UNLIMITED;

        @Override
        public PlanLimits getPlanLimits(String tenantId) {
            return planLimits;
        }

        public void setPlanLimits(PlanLimits planLimits) {
            this.planLimits = planLimits;
        }
    }

    public static class StartedJobRecorder {

        private final List<Long> startedJobIds = new CopyOnWriteArrayList<>();

        public void clear() {
            startedJobIds.clear();
        }

        public List<Long> getStartedJobIds() {
            return List.copyOf(startedJobIds);
        }

        @EventListener
        void onStartJobEvent(StartJobEvent startJobEvent) {
            startedJobIds.add(startJobEvent.getJobId());
        }
    }
}
