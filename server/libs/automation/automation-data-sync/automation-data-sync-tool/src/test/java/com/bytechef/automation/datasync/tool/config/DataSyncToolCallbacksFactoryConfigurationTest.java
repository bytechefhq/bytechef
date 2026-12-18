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

package com.bytechef.automation.datasync.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.scheduler.TriggerScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @author Ivica Cardic
 */
class DataSyncToolCallbacksFactoryConfigurationTest {

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(DataSyncToolCallbacksFactoryConfiguration.class))
        .withBean(ClusterElementDefinitionService.class, () -> mock(ClusterElementDefinitionService.class))
        .withBean(ComponentDefinitionService.class, () -> mock(ComponentDefinitionService.class))
        .withBean(TriggerScheduler.class, () -> mock(TriggerScheduler.class));

    @Test
    void testStartsWithoutTheFactoryWhenTheDataSyncModulesAreAbsent() {
        applicationContextRunner.run(
            applicationContext -> assertThat(applicationContext).hasNotFailed()
                .doesNotHaveBean(DataSyncToolCallbacksFactory.class));
    }

    @Test
    void testCreatesTheFactoryForTheDataSyncFacade() {
        applicationContextRunner.withBean(DataSyncFacade.class, () -> mock(DataSyncFacade.class))
            .run(applicationContext -> assertThat(applicationContext).hasSingleBean(
                DataSyncToolCallbacksFactory.class));
    }
}
