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
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireText;

import com.bytechef.automation.datasync.facade.DataSyncFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class CreateDataSyncToolCallback extends AbstractDataSyncToolCallback<CreateDataSyncToolCallback.CreateDataSyncInput> {

    static final String TOOL_NAME = "createDataSync";

    private static final String DESCRIPTION = """
        Create a Data Sync in the current workspace, inside an existing project (projectId) or a new project
        named after it. Use it when the user wants to copy, import, export or synchronise records between two
        systems with a field mapping; a request that needs other steps is a workflow. Never call createProject
        and createDataSync in the same step. The new Data Sync has a MANUAL trigger and no source, destination
        or mapping, so continue with setDataSyncElement for the SOURCE and the DESTINATION, setDataSyncMapping
        and setDataSyncTrigger. It cannot be published before both sides are set. Returns the new id, name,
        title and projectId.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "title": {"type": "string", "description": "Display title, at most 255 characters"},
                    "description": {"type": "string", "description": "Optional description, at most 1024 characters"},
                    "projectId": {"type": "integer", "description": "Optional id of an existing project. When omitted a project named after the Data Sync is created."}
                },
                "required": ["title"]
            }""";

    private final DataSyncFacade dataSyncFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    CreateDataSyncToolCallback(DataSyncFacade dataSyncFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, CreateDataSyncInput.class);

        this.dataSyncFacade = dataSyncFacade;
    }

    @Override
    protected Object execute(CreateDataSyncInput input, @Nullable ToolContext toolContext) {
        String title = requireText(input.title(), "title");
        long workspaceId = getWorkspaceId(toolContext);

        return DataSyncSummary.of(
            dataSyncFacade.createDataSync(title, input.description(), workspaceId, input.projectId()));
    }

    record CreateDataSyncInput(@Nullable String title, @Nullable String description, @Nullable Long projectId) {
    }
}
