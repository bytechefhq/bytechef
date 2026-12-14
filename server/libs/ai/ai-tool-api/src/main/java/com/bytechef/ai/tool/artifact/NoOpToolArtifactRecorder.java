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

package com.bytechef.ai.tool.artifact;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class NoOpToolArtifactRecorder implements ToolArtifactRecorder {

    @Override
    public void record(
        String threadId, @Nullable Long userId, String artifactType, ToolArtifactAction action, String artifactId,
        String artifactName) {
    }

    @Override
    public void record(
        String threadId, @Nullable Long userId, String artifactType, ToolArtifactAction action, String artifactId,
        String artifactName, @Nullable Map<String, Object> metadata) {
    }

    @Override
    public void recordReference(
        String threadId, @Nullable Long userId, String artifactType, String artifactId, String artifactName) {
    }

    @Override
    public void recordWorkflowArtifact(
        @Nullable ToolContext toolContext, boolean created, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {
    }

    @Override
    public void recordWorkflowReference(
        String threadId, @Nullable Long userId, String workflowId, long projectId,
        @Nullable Long projectWorkflowId, String workflowName) {
    }
}
