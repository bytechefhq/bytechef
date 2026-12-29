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

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.commons.util.JsonUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
public class GetAssetFileContentToolCallback implements ToolCallback {

    private static final Set<String> TEXT_MIME_TYPES = Set.of(
        "application/javascript", "application/json", "application/x-sh", "application/x-yaml", "application/xml",
        "application/yaml", "message/rfc822");

    private static final Logger log = LoggerFactory.getLogger(GetAssetFileContentToolCallback.class);

    private static final long MAX_BYTES = 1_048_576L;

    private static final String DESCRIPTION = """
        Read the text content of a workspace file by id. Only text-based mime types are returned;
        binary files and files larger than 1 MB are refused with an error. Use listAssetFiles
        first to find the file id.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "id": {"type": "integer", "description": "Workspace file id"}
            },
            "required": ["id"]
        }""";

    private final AssetFileFacade facade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public GetAssetFileContentToolCallback(AssetFileFacade facade) {
        this.facade = facade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name("getAssetFileContent")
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
            GetAssetFileContentInput input = JsonUtils.read(toolInput, GetAssetFileContentInput.class);

            if (input.id() == null) {
                return toolError("Missing required field: id");
            }

            AutomationToolInvocationContext invocationContext =
                AutomationToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return toolError("No workspace context available for the current invocation");
            }

            AssetFile file;

            try {
                file = AssetFileToolLookup.findInEnvironment(
                    facade, input.id(), workspaceId,
                    AutomationToolInvocationContext.resolveEnvironmentOrDefault(invocationContext));
            } catch (AssetFileNotFoundException | IllegalArgumentException exception) {
                return toolError(exception.getMessage());
            }

            if (file.getSizeBytes() > MAX_BYTES) {
                return toolError(
                    "File is too large (%d bytes, limit %d)".formatted(file.getSizeBytes(), MAX_BYTES));
            }

            String mimeType = file.getMimeType();

            if (mimeType == null || !isTextMime(mimeType)) {
                return toolError("Unsupported mime type for text read: %s".formatted(mimeType));
            }

            String content;

            try (InputStream stream = facade.downloadContent(input.id())) {
                content = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }

            return JsonUtils.write(
                new GetAssetFileContentOutput(file.getId(), file.getName(), mimeType, content));
        } catch (IOException exception) {
            return toolError("Failed to read workspace file content: " + exception.getMessage());
        } catch (RuntimeException exception) {
            log.warn("getAssetFileContent failed: {}", exception.toString(), exception);

            return toolError("getAssetFileContent failed (" + exception.getClass()
                .getSimpleName() + ")");
        }
    }

    private static boolean isTextMime(String mimeType) {
        return mimeType.startsWith("text/") || mimeType.endsWith("+json") || mimeType.endsWith("+xml") ||
            TEXT_MIME_TYPES.contains(mimeType);
    }

    private String toolError(String message) {
        try {
            return JsonUtils.write(Map.of("error", message));
        } catch (JacksonException exception) {
            return "{\"error\":\"serialization failure\"}";
        }
    }

    public record GetAssetFileContentInput(Long id) {
    }

    public record GetAssetFileContentOutput(long id, String name, String mimeType, String content) {
    }
}
