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

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.tool.DataSyncToolCallbacksFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.scheduler.TriggerScheduler;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * @author Ivica Cardic
 */
@AutoConfiguration
public class DataSyncToolCallbacksFactoryConfiguration {

    @Bean
    @ConditionalOnBean(DataSyncFacade.class)
    DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory(
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService, DataSyncFacade dataSyncFacade,
        TriggerScheduler triggerScheduler) {

        return new DataSyncToolCallbacksFactory(
            clusterElementDefinitionService, componentDefinitionService, dataSyncFacade, triggerScheduler);
    }
}
