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

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireDataSyncId;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class DeleteDataSyncToolCallback extends AbstractDataSyncToolCallback<DeleteDataSyncToolCallback.DeleteDataSyncInput> {

    static final String TOOL_NAME = "deleteDataSync";

    private static final String DESCRIPTION = """
        Delete a Data Sync with its source, destination, mapping and generated workflow in every version. This
        cannot be undone, so name the Data Sync and get the user's explicit confirmation first. It is refused
        while the Data Sync is switched on in a deployment. Switching off the deployment is not enough: ask the
        user to switch off the Data Sync itself on the Data Syncs tab of that deployment. The project stays.""";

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
    DeleteDataSyncToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, DeleteDataSyncInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(DeleteDataSyncInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireDataSyncId(input.dataSyncId(), dataSyncFacade, toolContext);

        dataSyncFacade.deleteDataSync(dataSyncId);

        return Map.of("deleted", true, "dataSyncId", dataSyncId);
    }

    record DeleteDataSyncInput(@Nullable Long dataSyncId) {
    }
}
