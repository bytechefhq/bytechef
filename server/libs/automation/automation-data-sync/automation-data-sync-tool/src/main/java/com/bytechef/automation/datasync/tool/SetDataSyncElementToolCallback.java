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

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.DATA_STREAM_COMPONENT_NAME;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.DATA_STREAM_COMPONENT_VERSION;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.MAPPINGS;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.fetchElement;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireInput;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireSideKind;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireText;

import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class SetDataSyncElementToolCallback
    extends AbstractDataSyncToolCallback<SetDataSyncElementToolCallback.SetDataSyncElementInput> {

    static final String TOOL_NAME = "setDataSyncElement";

    private static final String DESCRIPTION = """
        Set the source or the destination of a Data Sync: the operation, its parameters and its connection.
        componentName, componentVersion and operationName come from searchDataSyncOperations. Everything about
        that side is replaced, so omitted parameters or connectionId are cleared; to change only those, use
        updateDataSyncElement. WARNING: choosing a different component, version or operation DELETES the existing
        field mapping, so it is refused while there is one unless deleteMapping is true. Get the user's confirmation
        before you pass it, and build the mapping again afterwards with listDataSyncFields and setDataSyncMapping.
        You cannot attach the file that a CSV or JSON file operation needs: it takes a reference to a file already
        stored in ByteChef, so ask the user for that. Returns the operation, connectionId and mappingDeleted.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "dataSyncId": {"type": "integer", "description": "Data Sync id from listDataSyncs"},
                    "kind": {"type": "string", "enum": ["SOURCE", "DESTINATION"], "description": "Side of the Data Sync"},
                    "componentName": {"type": "string", "description": "Component name from searchDataSyncOperations"},
                    "componentVersion": {"type": "integer", "description": "Component version from searchDataSyncOperations"},
                    "operationName": {"type": "string", "description": "Operation name from searchDataSyncOperations"},
                    "parameters": {"type": "object", "description": "Values of the operation's properties, keyed by property name"},
                    "connectionId": {"type": "integer", "description": "Id of a workspace connection of the same component"},
                    "deleteMapping": {"type": "boolean", "description": "true only after the user agreed to lose the field mapping"}
                },
                "required": ["dataSyncId", "kind", "componentName", "componentVersion", "operationName"]
            }""";

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    SetDataSyncElementToolCallback(
        ClusterElementDefinitionService clusterElementDefinitionService, DataSyncFacade dataSyncFacade) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, SetDataSyncElementInput.class);

        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(SetDataSyncElementInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireInput(input.dataSyncId(), "dataSyncId");
        Kind kind = requireSideKind(input.kind());
        String componentName = requireText(input.componentName(), "componentName");
        int componentVersion = requireInput(input.componentVersion(), "componentVersion");
        String operationName = requireText(input.operationName(), "operationName");

        checkOperation(kind, componentName, componentVersion, operationName);

        DataSyncDTO dataSyncDTO = dataSyncFacade.getDataSync(dataSyncId);

        int mappedFieldCount = countMappedFields(dataSyncDTO);

        boolean mappingDeleted = mappedFieldCount > 0 && fetchElement(dataSyncDTO, kind)
            .map(element -> !componentName.equals(element.getComponentName()) ||
                componentVersion != element.getComponentVersion() ||
                !operationName.equals(element.getOperationName()))
            .orElse(true);

        if (mappingDeleted && !Boolean.TRUE.equals(input.deleteMapping())) {
            throw new IllegalArgumentException(
                ("Changing the %s operation deletes the field mapping of Data Sync %d (%d mapped field(s)). Ask the " +
                    "user first, then call setDataSyncElement again with deleteMapping true. To change only the " +
                    "parameters or the connection, use updateDataSyncElement.").formatted(
                        kind, dataSyncId, mappedFieldCount));
        }

        DataSyncElement element = dataSyncFacade.setDataSyncElement(
            dataSyncId, kind, componentName, componentVersion, operationName, input.parameters(),
            input.connectionId());

        return new SetDataSyncElementOutput(
            dataSyncId, kind, element.getComponentName(), element.getComponentVersion(), element.getOperationName(),
            element.getConnectionId(), mappingDeleted);
    }

    private void checkOperation(Kind kind, String componentName, int componentVersion, String operationName) {
        List<ClusterElementDefinition> clusterElementDefinitions =
            clusterElementDefinitionService.getRootClusterElementDefinitions(
                DATA_STREAM_COMPONENT_NAME, DATA_STREAM_COMPONENT_VERSION, kind.name());

        boolean available = clusterElementDefinitions.stream()
            .anyMatch(definition -> componentName.equals(definition.getComponentName()) &&
                componentVersion == definition.getComponentVersion() && operationName.equals(definition.getName()));

        if (!available) {
            throw new IllegalArgumentException(
                "%s/v%d/%s is not a %s operation; find one with searchDataSyncOperations".formatted(
                    componentName, componentVersion, operationName, kind));
        }
    }

    private static int countMappedFields(DataSyncDTO dataSyncDTO) {
        return fetchElement(dataSyncDTO, Kind.PROCESSOR)
            .map(DataSyncElement::getParameters)
            .map(parameters -> parameters.get(MAPPINGS))
            .map(mappings -> mappings instanceof List<?> list ? list.size() : 0)
            .orElse(0);
    }

    record SetDataSyncElementOutput(
        long dataSyncId, Kind kind, String componentName, int componentVersion, String operationName,
        @Nullable Long connectionId, boolean mappingDeleted) {
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    record SetDataSyncElementInput(
        @Nullable Long dataSyncId, @Nullable Kind kind, @Nullable String componentName,
        @Nullable Integer componentVersion, @Nullable String operationName, @Nullable Map<String, Object> parameters,
        @Nullable Long connectionId, @Nullable Boolean deleteMapping) {
    }
}
