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
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class UpdateDataSyncToolCallback extends AbstractDataSyncToolCallback<UpdateDataSyncToolCallback.UpdateDataSyncInput> {

    static final String TOOL_NAME = "updateDataSync";

    private static final String DESCRIPTION = """
        Change the title or the description of a Data Sync. An omitted field keeps its current value. Use
        setDataSyncElement, updateDataSyncElement, setDataSyncMapping and setDataSyncTrigger for everything
        else. Returns the updated Data Sync.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "dataSyncId": {"type": "integer", "description": "Data Sync id from listDataSyncs"},
                "title": {"type": "string", "description": "New display title"},
                "description": {"type": "string", "description": "New description"}
            },
            "required": ["dataSyncId"]
        }""";

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    UpdateDataSyncToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, UpdateDataSyncInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(UpdateDataSyncInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireDataSyncId(input.dataSyncId(), dataSyncFacade, toolContext);

        if (input.title() == null && input.description() == null) {
            throw new IllegalArgumentException("title or description is required");
        }

        return DataSyncSummary.of(dataSyncFacade.updateDataSync(dataSyncId, input.title(), input.description()));
    }

    record UpdateDataSyncInput(@Nullable Long dataSyncId, @Nullable String title, @Nullable String description) {
    }
}
