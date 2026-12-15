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

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.getWorkspaceId;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireInput;

import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class GetDataSyncToolCallback extends AbstractDataSyncToolCallback<GetDataSyncToolCallback.GetDataSyncInput> {

    static final String TOOL_NAME = "getDataSync";

    private static final String DESCRIPTION = """
        Get one Data Sync with its trigger and elements. Always call it before changing an existing Data Sync.
        elements holds at most one SOURCE, one DESTINATION and one PROCESSOR, each with its componentName,
        componentVersion, operationName, parameters and connectionId. The PROCESSOR is the field mapping: its
        parameters.mappings lists the {sourceField, destinationField} pairs, and without any pair every source record
        is passed on unchanged. triggerParameters holds the cron expression and timezone of a SCHEDULE trigger.
        projectId is the project to publish and deploy.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "dataSyncId": {"type": "integer", "description": "Data Sync id from listDataSyncs"}
            },
            "required": ["dataSyncId"]
        }""";

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    GetDataSyncToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, GetDataSyncInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(GetDataSyncInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireInput(input.dataSyncId(), "dataSyncId");
        Long workspaceId = getWorkspaceId(toolContext);

        DataSyncDTO dataSyncDTO = dataSyncFacade.getDataSync(dataSyncId);

        DataSync dataSync = dataSyncDTO.dataSync();

        if (!workspaceId.equals(dataSync.getWorkspaceId())) {
            throw new NoSuchElementException("Data Sync " + dataSyncId + " was not found in this workspace");
        }

        return toOutput(dataSyncDTO);
    }

    private static GetDataSyncOutput toOutput(DataSyncDTO dataSyncDTO) {
        DataSync dataSync = dataSyncDTO.dataSync();
        List<DataSyncElement> elements = dataSyncDTO.elements();

        return new GetDataSyncOutput(
            dataSync.getId(), dataSync.getName(), dataSync.getTitle(), dataSync.getDescription(),
            dataSyncDTO.projectId(), dataSync.getTriggerType(), dataSync.getTriggerParameters(),
            elements.stream()
                .map(GetDataSyncToolCallback::toElementOutput)
                .toList(),
            dataSyncDTO.lastPublishedVersion());
    }

    private static ElementOutput toElementOutput(DataSyncElement element) {
        return new ElementOutput(
            element.getKind(), element.getComponentName(), element.getComponentVersion(), element.getOperationName(),
            element.getParameters(), element.getConnectionId());
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    record ElementOutput(
        Kind kind, String componentName, int componentVersion, String operationName, Map<String, ?> parameters,
        @Nullable Long connectionId) {
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    record GetDataSyncOutput(
        Long id, String name, String title, @Nullable String description, long projectId, TriggerType triggerType,
        Map<String, ?> triggerParameters, List<ElementOutput> elements, int lastPublishedVersion) {
    }

    record GetDataSyncInput(@Nullable Long dataSyncId) {
    }
}
