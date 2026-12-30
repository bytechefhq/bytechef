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

package com.bytechef.platform.plan.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.plan.provider.PlanLimitsProvider;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.handler.NoUnboundElementsBindHandler;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.FileSystemResource;

/**
 * @author Ivica Cardic
 */
class PlatformPlanAutoConfigurationTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "../../../../apps/server-app/src/main/resources/config/application-bytechef.yml",
        "../../../../ee/libs/config/microservice-config/src/main/resources/config/microservice.yml"
    })
    void testShippedConfigurationHasNoLimits(String path) {
        ApplicationProperties.Plan plan = bindShippedPlan(path);

        contextRunner(plan).run(context -> {
            PlanLimitsProvider planLimitsProvider = context.getBean(PlanLimitsProvider.class);

            assertThat(planLimitsProvider.getPlanLimits("tenant1"))
                .isEqualTo(new PlanLimits(null, null, null, null, null, 2, Duration.ofHours(25)));
        });
    }

    @Test
    void testConfiguredLimitsApplyToEveryTenant() {
        contextRunner(createPlan(600, 60)).run(context -> {
            PlanLimitsProvider planLimitsProvider = context.getBean(PlanLimitsProvider.class);

            assertThat(planLimitsProvider.getPlanLimits("tenant1"))
                .isEqualTo(new PlanLimits(600, null, null, null, 60, 2, null));
            assertThat(planLimitsProvider.getPlanLimits("tenant2"))
                .isEqualTo(new PlanLimits(600, null, null, null, 60, 2, null));
        });
    }

    @Test
    void testEachLimitIsReadFromItsOwnProperty() {
        Binder binder = new Binder(
            new MapConfigurationPropertySource(
                Map.of(
                    "bytechef.plan.limits.api-requests-per-minute", "600",
                    "bytechef.plan.limits.async-requests-per-minute", "300", "bytechef.plan.limits.burst-multiplier",
                    "3",
                    "bytechef.plan.limits.connected-user-requests-per-minute", "40",
                    "bytechef.plan.limits.max-concurrent-executions", "20",
                    "bytechef.plan.limits.stale-execution-after", "30h",
                    "bytechef.plan.limits.sync-requests-per-minute", "60")));

        ApplicationProperties.Plan plan = binder
            .bind(
                "bytechef.plan", Bindable.of(ApplicationProperties.Plan.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        contextRunner(plan).run(context -> {
            PlanLimitsProvider planLimitsProvider = context.getBean(PlanLimitsProvider.class);

            PlanLimits planLimits = planLimitsProvider.getPlanLimits("tenant1");

            assertThat(planLimits.apiRequestsPerMinute()).isEqualTo(600);
            assertThat(planLimits.asyncRequestsPerMinute()).isEqualTo(300);
            assertThat(planLimits.connectedUserRequestsPerMinute()).isEqualTo(40);
            assertThat(planLimits.maxConcurrentExecutions()).isEqualTo(20);
            assertThat(planLimits.staleExecutionAfter()).isEqualTo(Duration.ofHours(30));
            assertThat(planLimits.burstMultiplier()).isEqualTo(3);
            assertThat(planLimits.syncRequestsPerMinute()).isEqualTo(60);
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {
        0, -5
    })
    void testLimitBelowOneFailsStartup(int limit) {
        contextRunner(createPlan(limit, null)).run(context -> assertThat(context).getFailure()
            .rootCause()
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("apiRequestsPerMinute"));
    }

    @Test
    void testAnotherProviderReplacesTheDefault() {
        PlanLimitsProvider customPlanLimitsProvider = tenantId -> PlanLimits.UNLIMITED;

        contextRunner(createPlan(600, 60))
            .withBean("customPlanLimitsProvider", PlanLimitsProvider.class, () -> customPlanLimitsProvider)
            .run(context -> assertThat(context.getBean(PlanLimitsProvider.class)).isSameAs(customPlanLimitsProvider));
    }

    private static ApplicationProperties.Plan bindShippedPlan(String path) {
        YamlPropertiesFactoryBean yamlPropertiesFactoryBean = new YamlPropertiesFactoryBean();

        yamlPropertiesFactoryBean.setResources(new FileSystemResource(path));

        Properties properties = Objects.requireNonNull(yamlPropertiesFactoryBean.getObject());

        Binder binder = new Binder(new MapConfigurationPropertySource(properties));

        return binder
            .bind(
                "bytechef.plan", Bindable.of(ApplicationProperties.Plan.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();
    }

    private static ApplicationContextRunner contextRunner(ApplicationProperties.Plan plan) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        applicationProperties.setPlan(plan);

        return new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PlatformPlanAutoConfiguration.class))
            .withBean(ApplicationProperties.class, () -> applicationProperties);
    }

    private static ApplicationProperties.Plan createPlan(Integer apiRequestsPerMinute, Integer syncRequestsPerMinute) {
        ApplicationProperties.Plan plan = new ApplicationProperties.Plan();

        ApplicationProperties.Plan.Limits limits = plan.getLimits();

        limits.setApiRequestsPerMinute(apiRequestsPerMinute);
        limits.setBurstMultiplier(2);
        limits.setSyncRequestsPerMinute(syncRequestsPerMinute);

        return plan;
    }
}
