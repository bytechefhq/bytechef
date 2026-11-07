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

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.tool.CreateBinaryAssetFileToolCallback.CreateBinaryAssetFileOutput;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
class CreateBinaryAssetFileToolCallbackIntTest extends AbstractAssetFileToolIntTest {

    private static final String INPUT_TEMPLATE = "{\"filename\":\"%s\",\"mimeType\":\"%s\",\"base64Content\":\"%s\"}";

    @Test
    void testToolDefinitionExposesCreateBinaryAssetFileName() {
        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(assetFileFacade);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        assertThat(toolDefinition.name()).isEqualTo("createBinaryAssetFile");
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("binaryFiles")
    void testCallSavesBinaryAndReturnsAssetMetadata(String filename, String mimeType, byte[] data, String prompt) {
        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(assetFileFacade);

        ToolContext toolContext = new ToolContext(
            Map.of(
                AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId,
                AutomationToolInvocationContext.TOOL_CONTEXT_AGENT_SOURCE_KEY, "AI_HUB",
                AutomationToolInvocationContext.TOOL_CONTEXT_LAST_USER_PROMPT_KEY, prompt));

        String result = toolCallback.call(INPUT_TEMPLATE.formatted(filename, mimeType, encode(data)), toolContext);

        CreateBinaryAssetFileOutput output = JsonUtils.read(result, CreateBinaryAssetFileOutput.class);

        AssetFile assetFile = assetFileFacade.findByIdInWorkspace(output.id(), workspaceId);

        assertThat(output.name()).isEqualTo(filename);
        assertThat(output.sizeBytes()).isEqualTo(data.length);
        assertThat(output.downloadUrl()).isEqualTo(
            "/api/automation/internal/asset-files/%d/content".formatted(output.id()));
        assertThat(assetFile.getMimeType()).isEqualTo(mimeType);
        assertThat(assetFile.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(readBytes(output.id())).isEqualTo(data);
    }

    @Test
    void testCallReturnsErrorOnDisallowedMimeType() {
        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(assetFileFacade);

        String result = toolCallback.call(
            INPUT_TEMPLATE.formatted("archive.zip", "application/zip", "dGVzdA=="), workspaceToolContext(workspaceId));

        assertThat(result).contains("error")
            .containsIgnoringCase("mime");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testCallRejectsOversizeBase64BeforeDecoding() {
        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(
            assetFileFacade, null, 6);

        String result = toolCallback.call(
            INPUT_TEMPLATE.formatted("big.png", "image/png", "AAAAAAAAA"), workspaceToolContext(workspaceId));

        assertThat(result).contains("error")
            .containsIgnoringCase("maximum allowed size");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testOversizeRejectionFiresBeforeDecodeAttempt() {
        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(
            assetFileFacade, null, 6);

        String result = toolCallback.call(
            INPUT_TEMPLATE.formatted("big.png", "image/png", "!!!!!!!!!"), workspaceToolContext(workspaceId));

        assertThat(result).containsIgnoringCase("maximum allowed size")
            .doesNotContainIgnoringCase("invalid base64");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testMaxBinaryBytesConstantPinnedAt64MiB() {
        assertThat(CreateBinaryAssetFileToolCallback.MAX_BINARY_BYTES).isEqualTo(64 * 1024 * 1024);
    }

    @Test
    void testBoundaryAtExactlyMaxBytes() {
        int bound = 6;
        byte[] data = new byte[bound];

        for (int index = 0; index < bound; index++) {
            data[index] = (byte) index;
        }

        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(
            assetFileFacade, null, bound);

        ToolContext toolContext = new ToolContext(
            Map.of(
                AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId,
                AutomationToolInvocationContext.TOOL_CONTEXT_AGENT_SOURCE_KEY, "AI_HUB"));

        String result =
            toolCallback.call(INPUT_TEMPLATE.formatted("at-cap.png", "image/png", encode(data)), toolContext);

        assertThat(result).doesNotContainIgnoringCase("maximum allowed size");

        CreateBinaryAssetFileOutput output = JsonUtils.read(result, CreateBinaryAssetFileOutput.class);

        assertThat(output.name()).isEqualTo("at-cap.png");
        assertThat(readBytes(output.id())).isEqualTo(data);
    }

    @Test
    void testBoundaryJustOverMaxBytes() {
        int bound = 6;

        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(
            assetFileFacade, null, bound);

        String result = toolCallback.call(
            INPUT_TEMPLATE.formatted("over-cap.png", "image/png", encode(new byte[bound + 1])),
            workspaceToolContext(workspaceId));

        assertThat(result).containsIgnoringCase("maximum allowed size");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testCallReturnsErrorOnInvalidBase64() {
        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(assetFileFacade);

        String result = toolCallback.call(
            INPUT_TEMPLATE.formatted("image.png", "image/png", "!!!not-base64!!!"), workspaceToolContext(workspaceId));

        assertThat(result).contains("error")
            .containsIgnoringCase("base64");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testCallSurfacesQuotaLimitInsteadOfOpaqueExceptionName() {
        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(assetFileFacade);

        long maxFileSizeBytes = assetFileFacade.getMaxFileSizeBytes();

        byte[] data = new byte[Math.toIntExact(maxFileSizeBytes + 1)];

        String result = toolCallback.call(
            INPUT_TEMPLATE.formatted("banner.png", "image/png", encode(data)), workspaceToolContext(workspaceId));

        assertThat(result).contains("limit of " + maxFileSizeBytes + " bytes")
            .contains("attempted " + (maxFileSizeBytes + 1) + " bytes")
            .doesNotContain("AssetFileQuotaExceededException");
        assertThat(countAssetFiles()).isZero();
    }

    @Test
    void testCallCreatesTheFileInTheToolContextWorkspace() {
        CreateBinaryAssetFileToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(assetFileFacade);

        ToolContext toolContext = new ToolContext(
            Map.of(
                AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, otherWorkspaceId,
                AutomationToolInvocationContext.TOOL_CONTEXT_AGENT_SOURCE_KEY, "ASSET_FILE",
                AutomationToolInvocationContext.TOOL_CONTEXT_LAST_USER_PROMPT_KEY, "tool-context prompt"));

        byte[] data = {
            1, 2, 3, 4
        };

        String result =
            toolCallback.call(INPUT_TEMPLATE.formatted("banner.png", "image/png", encode(data)), toolContext);

        CreateBinaryAssetFileOutput output = JsonUtils.read(result, CreateBinaryAssetFileOutput.class);

        List<AssetFile> otherWorkspaceAssetFiles = assetFileFacade.findAllByWorkspaceIdAndEnvironment(
            otherWorkspaceId, Environment.DEVELOPMENT.ordinal(), null);
        List<AssetFile> workspaceAssetFiles = assetFileFacade.findAllByWorkspaceIdAndEnvironment(
            workspaceId, Environment.DEVELOPMENT.ordinal(), null);

        assertThat(otherWorkspaceAssetFiles).extracting(AssetFile::getId)
            .containsExactly(output.id());
        assertThat(workspaceAssetFiles).isEmpty();
    }

    static Stream<Arguments> binaryFiles() {
        return Stream.of(
            Arguments.of(
                "logo.png", "image/png", new byte[] {
                    (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
                }, "generate a logo"),
            Arguments.of(
                "report.pdf", "application/pdf", new byte[] {
                    0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x34
                }, "save the report"),
            Arguments.of(
                "celebration.gif", "image/gif", new byte[] {
                    0x47, 0x49, 0x46, 0x38, 0x39, 0x61
                }, "attach a gif"));
    }

    private static String encode(byte[] data) {
        Base64.Encoder encoder = Base64.getEncoder();

        return encoder.encodeToString(data);
    }
}
