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
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class UpdateAssetFileContentToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(UpdateAssetFileContentToolCallback.class);

    static final long MAX_CONTENT_BYTES = 64L * 1024L * 1024L;

    private static final int UTF8_MAX_BYTES_PER_CHAR = 4;

    private static final String DESCRIPTION = """
        Replace the full content of an existing text file in the user's workspace. Use this when the
        user asks you to edit, revise, or rewrite a file that already exists (get the id from
        listAssetFiles and the current content from getAssetFileContent first). Supply the complete
        new content — this overwrites the file. For a brand-new file use createAssetFile instead.
        Before calling this, state which file you are about to overwrite and wait for the user to
        confirm in their next message, unless they already explicitly asked for this exact edit.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "assetFileId": {"type": "number", "description": "Id of the file to update, from listAssetFiles"},
                    "content": {"type": "string", "description": "Complete new file contents (replaces the old contents)"},
                    "mimeType": {"type": "string", "description": "Optional mime type; defaults to the file's current mime type"}
                },
                "required": ["assetFileId", "content"]
            }""";

    private final AssetFileFacade facade;
    private final @Nullable ToolArtifactRecorder artifactRecorder;
    private final ObjectProvider<AssetFileToolChangeGuard> assetFileToolChangeGuardProvider;
    private final long maxContentBytes;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateAssetFileContentToolCallback(
        AssetFileFacade facade, @Nullable ToolArtifactRecorder artifactRecorder,
        ObjectProvider<AssetFileToolChangeGuard> assetFileToolChangeGuardProvider) {

        this(facade, artifactRecorder, assetFileToolChangeGuardProvider, MAX_CONTENT_BYTES);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    UpdateAssetFileContentToolCallback(
        AssetFileFacade facade, @Nullable ToolArtifactRecorder artifactRecorder,
        ObjectProvider<AssetFileToolChangeGuard> assetFileToolChangeGuardProvider, long maxContentBytes) {

        this.facade = facade;
        this.artifactRecorder = artifactRecorder;
        this.assetFileToolChangeGuardProvider = assetFileToolChangeGuardProvider;
        this.maxContentBytes = maxContentBytes;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name("updateAssetFileContent")
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            UpdateAssetFileContentInput input = JsonUtils.read(toolInput, UpdateAssetFileContentInput.class);

            Long assetFileId = input.assetFileId();

            if (assetFileId == null) {
                return toolError("assetFileId is required");
            }

            String content = input.content();

            if (content == null) {
                return toolError("content is required");
            }

            long estimatedEncodedBytes = (long) content.length() * UTF8_MAX_BYTES_PER_CHAR;

            if (estimatedEncodedBytes > maxContentBytes) {
                return toolError(
                    "File content too large (~%d bytes, limit %d)".formatted(estimatedEncodedBytes, maxContentBytes));
            }

            AutomationToolInvocationContext invocationContext =
                AutomationToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return toolError(
                    "Workspace context unavailable - open this chat from the Files panel of a workspace.");
            }

            AssetFile existingAssetFile;

            try {
                existingAssetFile = AssetFileToolLookup.findInEnvironment(
                    facade, assetFileId, workspaceId,
                    AutomationToolInvocationContext.resolveEnvironmentOrDefault(invocationContext));
            } catch (AssetFileNotFoundException exception) {
                return toolError("File %d not found in the current workspace.".formatted(assetFileId));
            }

            Optional<String> refusal = fetchRefusal(assetFileId);

            if (refusal.isPresent()) {
                return toolError(refusal.get());
            }

            String mimeType = input.mimeType();
            String contentType = StringUtils.isNotBlank(mimeType) ? mimeType : existingAssetFile.getMimeType();

            byte[] contentBytes = content.getBytes(StandardCharsets.UTF_8);

            AssetFile updated = facade.updateContent(
                assetFileId, contentType, new ByteArrayInputStream(contentBytes));

            AssetFileArtifacts.record(
                artifactRecorder, toolContext, AssetFileArtifacts.FILE_ARTIFACT_TYPE, ToolArtifactAction.UPDATED,
                updated);

            return JsonUtils.write(
                new UpdateAssetFileContentOutput(updated.getId(), updated.getName(), updated.getSizeBytes()));
        } catch (JacksonException exception) {
            return toolError("Invalid tool input: " + exception.getMessage());
        } catch (RuntimeException exception) {
            log.warn("updateAssetFileContent failed: {}", exception.toString(), exception);

            return toolError("updateAssetFileContent failed (" + exception.getClass()
                .getSimpleName() + ")");
        }
    }

    private Optional<String> fetchRefusal(long assetFileId) {
        return assetFileToolChangeGuardProvider.orderedStream()
            .map(assetFileToolChangeGuard -> assetFileToolChangeGuard.fetchRefusal(assetFileId))
            .flatMap(Optional::stream)
            .findFirst();
    }

    private String toolError(String message) {
        try {
            return JsonUtils.write(Map.of("error", message));
        } catch (JacksonException exception) {
            return "{\"error\":\"serialization failure\"}";
        }
    }

    public record UpdateAssetFileContentInput(Long assetFileId, String content, @Nullable String mimeType) {
    }

    public record UpdateAssetFileContentOutput(long id, String name, long sizeBytes) {
    }
}
