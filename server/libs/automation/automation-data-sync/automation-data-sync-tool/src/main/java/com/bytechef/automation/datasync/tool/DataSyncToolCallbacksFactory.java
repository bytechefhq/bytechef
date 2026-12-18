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

package com.bytechef.automation.datasync.tool;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.scheduler.TriggerScheduler;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @author Ivica Cardic
 */
public class DataSyncToolCallbacksFactory {

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final DataSyncFacade dataSyncFacade;
    private final TriggerScheduler triggerScheduler;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public DataSyncToolCallbacksFactory(
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService, DataSyncFacade dataSyncFacade,
        TriggerScheduler triggerScheduler) {

        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentDefinitionService = componentDefinitionService;
        this.dataSyncFacade = dataSyncFacade;
        this.triggerScheduler = triggerScheduler;
    }

    public List<ToolCallback> readToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.add(new ListDataSyncsToolCallback(dataSyncFacade));
        toolCallbacks.add(new GetDataSyncToolCallback(dataSyncFacade));
        toolCallbacks.add(
            new SearchDataSyncOperationsToolCallback(clusterElementDefinitionService, componentDefinitionService));
        toolCallbacks.add(new ListDataSyncFieldsToolCallback(dataSyncFacade));

        return toolCallbacks;
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        toolCallbacks.add(new CreateDataSyncToolCallback(dataSyncFacade));
        toolCallbacks.add(new UpdateDataSyncToolCallback(dataSyncFacade));
        toolCallbacks.add(new DeleteDataSyncToolCallback(dataSyncFacade));
        toolCallbacks.add(new SetDataSyncElementToolCallback(clusterElementDefinitionService, dataSyncFacade));
        toolCallbacks.add(new UpdateDataSyncElementToolCallback(dataSyncFacade));
        toolCallbacks.add(new SetDataSyncMappingToolCallback(dataSyncFacade));
        toolCallbacks.add(new SetDataSyncTriggerToolCallback(dataSyncFacade, triggerScheduler));
        toolCallbacks.add(new RunDataSyncDeploymentToolCallback(dataSyncFacade));

        return toolCallbacks;
    }
}
