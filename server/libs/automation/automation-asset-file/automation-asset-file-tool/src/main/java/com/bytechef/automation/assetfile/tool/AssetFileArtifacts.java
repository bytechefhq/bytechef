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

package com.bytechef.automation.assetfile.tool;

import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
final class AssetFileArtifacts {

    static final String BINARY_FILE_ARTIFACT_TYPE = "BINARY_FILE";
    static final String FILE_ARTIFACT_TYPE = "FILE";

    private AssetFileArtifacts() {
    }

    static void record(
        @Nullable ToolArtifactRecorder artifactRecorder, @Nullable ToolContext toolContext, String artifactType,
        ToolArtifactAction action, AssetFile assetFile) {

        if (artifactRecorder == null) {
            return;
        }

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

        if (invocationContext == null) {
            return;
        }

        String conversationId = invocationContext.conversationId();
        Long userId = invocationContext.userId();

        if (conversationId == null || userId == null) {
            return;
        }

        artifactRecorder.record(
            conversationId, userId, artifactType, action, String.valueOf(assetFile.getId()), assetFile.getName());
    }
}
