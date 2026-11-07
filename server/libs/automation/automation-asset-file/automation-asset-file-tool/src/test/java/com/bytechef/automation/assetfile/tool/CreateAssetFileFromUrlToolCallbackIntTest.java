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

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.tool.CreateAssetFileFromUrlToolCallback.CreateAssetFileFromUrlOutput;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class CreateAssetFileFromUrlToolCallbackIntTest extends AbstractAssetFileToolIntTest {

    private static final byte[] PNG_DATA = {
        1, 2, 3
    };
    private static final String REPORT_CSV = "id,name\n1,alpha\n";

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance()
        .options(wireMockConfig()
            .dynamicPort()
            .http2PlainDisabled(true))
        .build();

    @Test
    void testCallStoresTextResponseThroughCreateFromAi() {
        stubFile("/report.csv", "text/csv; charset=utf-8", REPORT_CSV.getBytes(StandardCharsets.UTF_8));

        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(null);

        String result = toolCallback.call(urlInput("/report.csv"), workspaceToolContext(workspaceId));

        CreateAssetFileFromUrlOutput output = JsonUtils.read(result, CreateAssetFileFromUrlOutput.class);

        AssetFile assetFile = assetFileFacade.findByIdInWorkspace(output.id(), workspaceId);

        assertThat(output.name()).isEqualTo("report.csv");
        assertThat(assetFile.getMimeType()).isEqualTo("text/csv");
        assertThat(assetFile.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(readContent(output.id())).isEqualTo(REPORT_CSV);
    }

    @Test
    void testCallStoresBinaryResponseThroughCreateBinaryFromAi() {
        stubFile("/chart.png", "image/png", PNG_DATA);

        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(null);

        String result = toolCallback.call(urlInput("/chart.png"), workspaceToolContext(workspaceId));

        CreateAssetFileFromUrlOutput output = JsonUtils.read(result, CreateAssetFileFromUrlOutput.class);

        AssetFile assetFile = assetFileFacade.findByIdInWorkspace(output.id(), workspaceId);

        assertThat(output.name()).isEqualTo("chart.png");
        assertThat(assetFile.getMimeType()).isEqualTo("image/png");
        assertThat(readBytes(output.id())).isEqualTo(PNG_DATA);
    }

    @Test
    void testCallHonoursExplicitFilename() {
        stubFile("/raw", "text/markdown", "# hi".getBytes(StandardCharsets.UTF_8));

        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(null);

        String result = toolCallback.call(
            "{\"url\":\"%s\",\"filename\":\"notes.md\"}".formatted(url("/raw")), workspaceToolContext(workspaceId));

        CreateAssetFileFromUrlOutput output = JsonUtils.read(result, CreateAssetFileFromUrlOutput.class);

        AssetFile assetFile = assetFileFacade.findByIdInWorkspace(output.id(), workspaceId);

        assertThat(output.name()).isEqualTo("notes.md");
        assertThat(output.downloadUrl()).isEqualTo(
            "/api/automation/internal/asset-files/%d/content".formatted(output.id()));
        assertThat(output.sizeBytes()).isEqualTo(4L);
        assertThat(assetFile.getMimeType()).isEqualTo("text/markdown");
        assertThat(readContent(output.id())).isEqualTo("# hi");
    }

    @Test
    void testCallSurfacesQuotaLimitInsteadOfOpaqueExceptionName() {
        long maxFileSizeBytes = assetFileFacade.getMaxFileSizeBytes();

        String content = "a".repeat(Math.toIntExact(maxFileSizeBytes + 1));

        stubFile("/report.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));

        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(null);

        String result = toolCallback.call(urlInput("/report.csv"), workspaceToolContext(workspaceId));

        assertThat(result).contains("limit of " + maxFileSizeBytes + " bytes")
            .contains("attempted " + (maxFileSizeBytes + 1) + " bytes")
            .doesNotContain("AssetFileQuotaExceededException");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testCallRecordsTextArtifactKind() {
        stubFile("/report.csv", "text/csv", REPORT_CSV.getBytes(StandardCharsets.UTF_8));

        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(artifactRecorder);

        String result = toolCallback.call(urlInput("/report.csv"), conversationToolContext("thread-1"));

        CreateAssetFileFromUrlOutput output = JsonUtils.read(result, CreateAssetFileFromUrlOutput.class);

        verify(artifactRecorder).record(
            "thread-1", 3L, AssetFileArtifacts.FILE_ARTIFACT_TYPE, ToolArtifactAction.CREATED,
            String.valueOf(output.id()), "report.csv");
    }

    @Test
    void testCallRecordsBinaryArtifactKind() {
        stubFile("/chart.png", "image/png", PNG_DATA);

        ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);

        CreateAssetFileFromUrlToolCallback toolCallback = createToolCallback(artifactRecorder);

        String result = toolCallback.call(urlInput("/chart.png"), conversationToolContext("thread-2"));

        CreateAssetFileFromUrlOutput output = JsonUtils.read(result, CreateAssetFileFromUrlOutput.class);

        verify(artifactRecorder).record(
            "thread-2", 3L, AssetFileArtifacts.BINARY_FILE_ARTIFACT_TYPE, ToolArtifactAction.CREATED,
            String.valueOf(output.id()), "chart.png");
    }

    private ToolContext conversationToolContext(String conversationId) {
        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .userId(3L)
            .conversationId(conversationId)
            .build();

        Map<String, Object> toolContextMap = new HashMap<>(agentToolInvocationContext.toToolContext());

        toolContextMap.put(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);

        return new ToolContext(toolContextMap);
    }

    private CreateAssetFileFromUrlToolCallback createToolCallback(@Nullable ToolArtifactRecorder artifactRecorder) {
        return new CreateAssetFileFromUrlToolCallback(
            assetFileFacade, artifactRecorder, CreateAssetFileFromUrlToolCallback.createDefaultHttpClient(),
            CreateAssetFileFromUrlToolCallback.MAX_DOWNLOAD_BYTES, Set.of("localhost"));
    }

    private static void stubFile(String path, String contentType, byte[] body) {
        wireMock.stubFor(
            get(urlPathEqualTo(path)).willReturn(
                aResponse()
                    .withStatus(200)
                    .withHeader("Content-Type", contentType)
                    .withBody(body)));
    }

    private static String url(String path) {
        return "http://localhost:" + wireMock.getPort() + path;
    }

    private static String urlInput(String path) {
        return "{\"url\":\"%s\"}".formatted(url(path));
    }
}
