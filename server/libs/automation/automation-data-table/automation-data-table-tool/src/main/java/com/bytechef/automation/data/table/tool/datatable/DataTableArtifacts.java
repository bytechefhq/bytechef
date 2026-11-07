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

package com.bytechef.automation.data.table.tool.datatable;

import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class DataTableArtifacts {

    static final String ARTIFACT_TYPE = "DATA_TABLE";

    private DataTableArtifacts() {
    }

    static void record(
        @Nullable ToolArtifactRecorder artifactRecorder, @Nullable AgentToolInvocationContext invocationContext,
        ToolArtifactAction action, long dataTableId, String baseName, long environmentId) {

        if (artifactRecorder == null || invocationContext == null) {
            return;
        }

        String conversationId = invocationContext.conversationId();
        Long userId = invocationContext.userId();

        if (conversationId == null || userId == null) {
            return;
        }

        artifactRecorder.record(
            conversationId, userId, ARTIFACT_TYPE, action, String.valueOf(dataTableId), baseName,
            Map.of("environmentId", environmentId));
    }
}
