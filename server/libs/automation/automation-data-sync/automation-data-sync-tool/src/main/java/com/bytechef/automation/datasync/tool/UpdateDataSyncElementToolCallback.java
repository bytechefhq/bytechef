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

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.fetchElement;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireDataSyncId;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireSideKind;

import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class UpdateDataSyncElementToolCallback
    extends AbstractDataSyncToolCallback<UpdateDataSyncElementToolCallback.UpdateDataSyncElementInput> {

    static final String TOOL_NAME = "updateDataSyncElement";

    private static final String DESCRIPTION = """
        Change the parameters or the connection of the source or the destination of a Data Sync without changing
        its operation, which keeps the field mapping. An omitted field keeps its current value, but parameters
        replaces the whole parameter object, so send every parameter that should stay. When the change points to
        other fields, such as another table, check the mapping against listDataSyncFields afterwards.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "dataSyncId": {"type": "integer", "description": "Data Sync id from listDataSyncs"},
                    "kind": {"type": "string", "enum": ["SOURCE", "DESTINATION"], "description": "Side of the Data Sync"},
                    "parameters": {"type": "object", "description": "Values of the operation's properties, keyed by property name"},
                    "connectionId": {"type": "integer", "description": "Id of a workspace connection of the same component"}
                },
                "required": ["dataSyncId", "kind"]
            }""";

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    UpdateDataSyncElementToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, UpdateDataSyncElementInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(UpdateDataSyncElementInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireDataSyncId(input.dataSyncId(), dataSyncFacade, toolContext);
        Kind kind = requireSideKind(input.kind());

        if (input.parameters() == null && input.connectionId() == null) {
            throw new IllegalArgumentException("parameters or connectionId is required");
        }

        DataSyncDTO dataSyncDTO = dataSyncFacade.getDataSync(dataSyncId);

        DataSyncElement element = fetchElement(dataSyncDTO, kind)
            .orElseThrow(() -> new IllegalArgumentException(
                "Data Sync " + dataSyncId + " has no " + kind + "; set it with setDataSyncElement"));

        Map<String, ?> parameters = input.parameters() == null ? element.getParameters() : input.parameters();
        Long connectionId = input.connectionId() == null ? element.getConnectionId() : input.connectionId();

        dataSyncFacade.updateDataSyncElement(element.getId(), parameters, connectionId);

        return new UpdateDataSyncElementOutput(true, dataSyncId, kind, connectionId);
    }

    @SuppressFBWarnings({
        "EI_EXPOSE_REP", "EI_EXPOSE_REP2"
    })
    record UpdateDataSyncElementInput(
        @Nullable Long dataSyncId, @Nullable Kind kind, @Nullable Map<String, Object> parameters,
        @Nullable Long connectionId) {
    }

    record UpdateDataSyncElementOutput(boolean updated, long dataSyncId, Kind kind, @Nullable Long connectionId) {
    }
}
