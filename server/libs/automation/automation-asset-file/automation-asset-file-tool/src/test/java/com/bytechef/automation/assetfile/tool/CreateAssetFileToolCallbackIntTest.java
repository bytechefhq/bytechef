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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.tool.CreateAssetFileToolCallback.CreateAssetFileOutput;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class CreateAssetFileToolCallbackIntTest extends AbstractAssetFileToolIntTest {

    private static final String RUNBOOK_INPUT =
        "{\"filename\":\"runbook.md\",\"mimeType\":\"text/markdown\",\"content\":\"# runbook\"}";

    @Test
    void testCallStoresTheFileAndReturnsItsMetadata() {
        CreateAssetFileToolCallback toolCallback = new CreateAssetFileToolCallback(assetFileFacade);

        ToolContext toolContext = new ToolContext(
            Map.of(
                AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId,
                AutomationToolInvocationContext.TOOL_CONTEXT_AGENT_SOURCE_KEY, "WORKFLOW_EDITOR",
                AutomationToolInvocationContext.TOOL_CONTEXT_LAST_USER_PROMPT_KEY, "write a runbook"));

        String result = toolCallback.call(RUNBOOK_INPUT, toolContext);

        CreateAssetFileOutput output = JsonUtils.read(result, CreateAssetFileOutput.class);

        AssetFile assetFile = assetFileFacade.findByIdInWorkspace(output.id(), workspaceId);

        assertThat(output.name()).isEqualTo("runbook.md");
        assertThat(output.downloadUrl()).isEqualTo(
            "/api/automation/internal/asset-files/%d/content".formatted(output.id()));
        assertThat(output.sizeBytes()).isEqualTo(9L);
        assertThat(assetFile.getName()).isEqualTo("runbook.md");
        assertThat(assetFile.getMimeType()).isEqualTo("text/markdown");
        assertThat(assetFile.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(readContent(output.id())).isEqualTo("# runbook");
    }

    @Test
    void testCallCreatesTheFileInTheToolContextWorkspace() {
        CreateAssetFileToolCallback toolCallback = new CreateAssetFileToolCallback(assetFileFacade);

        ToolContext toolContext = new ToolContext(
            Map.of(
                AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, otherWorkspaceId,
                AutomationToolInvocationContext.TOOL_CONTEXT_AGENT_SOURCE_KEY, "WORKFLOW_CODE_EDITOR",
                AutomationToolInvocationContext.TOOL_CONTEXT_LAST_USER_PROMPT_KEY, "tool-context prompt"));

        String result = toolCallback.call(
            "{\"filename\":\"doc.md\",\"mimeType\":\"text/markdown\",\"content\":\"body\"}", toolContext);

        CreateAssetFileOutput output = JsonUtils.read(result, CreateAssetFileOutput.class);

        List<AssetFile> otherWorkspaceAssetFiles = assetFileFacade.findAllByWorkspaceIdAndEnvironment(
            otherWorkspaceId, Environment.DEVELOPMENT.ordinal(), null);
        List<AssetFile> workspaceAssetFiles = assetFileFacade.findAllByWorkspaceIdAndEnvironment(
            workspaceId, Environment.DEVELOPMENT.ordinal(), null);

        assertThat(otherWorkspaceAssetFiles).extracting(AssetFile::getId)
            .containsExactly(output.id());
        assertThat(workspaceAssetFiles).isEmpty();
    }

    @Test
    void testCallRecordsArtifactForTheSharedConversationContext() {
        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        CreateAssetFileToolCallback toolCallback = new CreateAssetFileToolCallback(assetFileFacade, artifactRecorder);

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .userId(3L)
            .environmentId(0L)
            .conversationId("thread-9")
            .build();

        Map<String, Object> toolContextMap = new HashMap<>(agentToolInvocationContext.toToolContext());

        toolContextMap.put(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);

        String result = toolCallback.call(RUNBOOK_INPUT, new ToolContext(toolContextMap));

        CreateAssetFileOutput output = JsonUtils.read(result, CreateAssetFileOutput.class);

        verify(artifactRecorder).record(
            "thread-9", 3L, AssetFileArtifacts.FILE_ARTIFACT_TYPE, ToolArtifactAction.CREATED,
            String.valueOf(output.id()), "runbook.md");
    }

    @Test
    void testCallRejectsDisallowedMime() {
        CreateAssetFileToolCallback toolCallback = new CreateAssetFileToolCallback(assetFileFacade);

        String result = toolCallback.call(
            "{\"filename\":\"x.png\",\"mimeType\":\"image/png\",\"content\":\"...\"}",
            workspaceToolContext(workspaceId));

        assertThat(result).contains("error")
            .containsIgnoringCase("mime");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testCallReturnsErrorWhenWorkspaceContextMissing() {
        CreateAssetFileToolCallback toolCallback = new CreateAssetFileToolCallback(assetFileFacade);

        String result = toolCallback.call(
            "{\"filename\":\"doc.md\",\"mimeType\":\"text/markdown\",\"content\":\"body\"}");

        assertThat(result).contains("error")
            .containsIgnoringCase("workspace context unavailable");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testMaxContentBytesPinnedAt64MiB() {
        assertThat(CreateAssetFileToolCallback.MAX_CONTENT_BYTES).isEqualTo(64L * 1024L * 1024L);
    }

    @Test
    void testCallRejectsPayloadWhereByteEstimateExceedsCap() {
        CreateAssetFileToolCallback toolCallback = new CreateAssetFileToolCallback(assetFileFacade, null, 10L);

        String result = toolCallback.call(
            "{\"filename\":\"doc.md\",\"mimeType\":\"text/markdown\",\"content\":\"abc\"}",
            workspaceToolContext(workspaceId));

        assertThat(result).contains("error")
            .containsIgnoringCase("too large");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testCallSurfacesQuotaLimitInsteadOfOpaqueExceptionName() {
        CreateAssetFileToolCallback toolCallback = new CreateAssetFileToolCallback(assetFileFacade);

        long maxFileSizeBytes = assetFileFacade.getMaxFileSizeBytes();

        String content = "a".repeat(Math.toIntExact(maxFileSizeBytes + 1));

        String result = toolCallback.call(
            "{\"filename\":\"runbook.md\",\"mimeType\":\"text/markdown\",\"content\":\"%s\"}".formatted(content),
            workspaceToolContext(workspaceId));

        assertThat(result).contains("limit of " + maxFileSizeBytes + " bytes")
            .contains("attempted " + (maxFileSizeBytes + 1) + " bytes")
            .doesNotContain("AssetFileQuotaExceededException");
        assertThat(countAssetFiles()).isZero();
    }
}
