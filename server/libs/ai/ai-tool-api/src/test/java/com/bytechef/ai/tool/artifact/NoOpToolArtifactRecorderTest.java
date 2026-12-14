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

import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class NoOpToolArtifactRecorderTest {

    private final NoOpToolArtifactRecorder toolArtifactRecorder = new NoOpToolArtifactRecorder();

    @Test
    void testRecordingDoesNothing() {
        assertThatCode(() -> {
            toolArtifactRecorder.record("thread", 1L, "dataTable", ToolArtifactAction.CREATED, "1", "Orders");
            toolArtifactRecorder.record(
                "thread", null, "dataTable", ToolArtifactAction.UPDATED, "1", "Orders", Map.of("rows", 2));
            toolArtifactRecorder.recordReference("thread", 1L, "dataTable", "1", "Orders");
            toolArtifactRecorder.recordWorkflowArtifact(null, true, "workflow", 1L, null, "Workflow");
            toolArtifactRecorder.recordWorkflowReference("thread", null, "workflow", 1L, 2L, "Workflow");
        }).doesNotThrowAnyException();
    }
}
