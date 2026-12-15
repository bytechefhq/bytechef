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

import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class ListDataSyncsToolCallback extends AbstractDataSyncToolCallback<ListDataSyncsToolCallback.ListDataSyncsInput> {

    static final String TOOL_NAME = "listDataSyncs";

    private static final String DESCRIPTION =
        """
            List the Data Syncs of the current workspace. A Data Sync copies records from a source (for example a
            CSV file or an Airtable table) to a destination through a field mapping, on demand or on a schedule. Use it to resolve a Data Sync the user names to its id. Returns a JSON array of
            {id, name, title, description, projectId, triggerType, lastPublishedVersion}; lastPublishedVersion is 0
            when the Data Sync was never published. Call getDataSync for the source, destination and mapping.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {

            }
        }""";

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    ListDataSyncsToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, ListDataSyncsInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(ListDataSyncsInput input, @Nullable ToolContext toolContext) {
        List<DataSyncDTO> dataSyncDTOs = dataSyncFacade.getDataSyncs(getWorkspaceId(toolContext));

        return dataSyncDTOs.stream()
            .map(DataSyncSummary::of)
            .toList();
    }

    record ListDataSyncsInput() {
    }
}
