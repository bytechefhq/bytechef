/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.ai.tool.artifact.ToolArtifactAction;
import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileQuotaExceededException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.artifact.exception.InvalidArtifactException;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
abstract class AbstractCreateArtifactToolCallback implements ToolCallback {

    static final int MAX_INPUT_BYTES = 1024 * 1024;
    static final int MAX_NAME_LENGTH = 200;

    private static final Pattern ILLEGAL_NAME_CHARACTERS_PATTERN = Pattern.compile("[/\\\\\"\\p{Cntrl}]");

    private final AssetFileFacade assetFileFacade;
    private final AiHubChatArtifactType artifactType;
    private final String extension;
    private final Pattern extensionPattern;
    private final String mimeType;
    private final @Nullable ToolArtifactRecorder toolArtifactRecorder;
    private final ToolDefinition toolDefinition;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    AbstractCreateArtifactToolCallback(
        ToolDefinition toolDefinition, String extension, Pattern extensionPattern, String mimeType,
        AiHubChatArtifactType artifactType,
        AssetFileFacade assetFileFacade, @Nullable ToolArtifactRecorder toolArtifactRecorder) {

        this.assetFileFacade = assetFileFacade;
        this.artifactType = artifactType;
        this.extension = extension;
        this.extensionPattern = extensionPattern;
        this.mimeType = mimeType;
        this.toolArtifactRecorder = toolArtifactRecorder;
        this.toolDefinition = toolDefinition;
    }

    abstract Artifact createArtifact(String toolInput);

    @Override
    public ToolDefinition getToolDefinition() {
        return toolDefinition;
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            byte[] toolInputBytes = toolInput.getBytes(StandardCharsets.UTF_8);

            if (toolInputBytes.length > MAX_INPUT_BYTES) {
                return ToolErrors.toolError("The input is too large, the limit is " + MAX_INPUT_BYTES + " bytes");
            }

            AgentToolInvocationContext invocationContext = AgentToolInvocationContext.fromToolContext(toolContext);

            Long workspaceId = invocationContext == null ? null : invocationContext.workspaceId();

            if (workspaceId == null) {
                return ToolErrors.toolError(
                    "Workspace context unavailable. Open this chat from the AI Hub of a workspace.");
            }

            Artifact artifact = createArtifact(toolInput);

            AssetFile assetFile = assetFileFacade.createBinaryFromAi(
                workspaceId, invocationContext.resolveEnvironmentOrDefault(), toFileName(artifact.fileName()), mimeType,
                artifact.content());

            recordArtifact(invocationContext, assetFile);

            return JsonUtils.write(
                new CreateArtifactOutput(
                    assetFile.getId(), assetFile.getName(),
                    "/api/automation/internal/asset-files/%d/content".formatted(assetFile.getId()),
                    assetFile.getSizeBytes()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (InvalidArtifactException exception) {
            return ToolErrors.toolError(exception.getMessage());
        } catch (AssetFileQuotaExceededException exception) {
            return ToolErrors.toolError(
                "The file does not fit the storage limit of " + exception.getLimit() + " bytes (needed " +
                    exception.getAttempted() + " bytes)");
        } catch (AccessDeniedException exception) {
            return ToolErrors.toolError("The user does not have permission to create files in this workspace");
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(getClass(), toolDefinition.name(), exception);
        }
    }

    private void recordArtifact(AgentToolInvocationContext invocationContext, AssetFile assetFile) {
        String conversationId = invocationContext.conversationId();
        Long userId = invocationContext.userId();

        if (toolArtifactRecorder == null || conversationId == null || userId == null) {
            return;
        }

        toolArtifactRecorder.record(
            conversationId, userId, artifactType.name(), ToolArtifactAction.CREATED,
            String.valueOf(assetFile.getId()), assetFile.getName());
    }

    private String toFileName(@Nullable String fileName) {
        if (StringUtils.isBlank(fileName)) {
            throw new InvalidArtifactException("filename is required");
        }

        Matcher matcher = ILLEGAL_NAME_CHARACTERS_PATTERN.matcher(fileName);

        String baseName = StringUtils.strip(matcher.replaceAll(""));

        Matcher extensionMatcher = extensionPattern.matcher(baseName);

        baseName = extensionMatcher.replaceFirst("");
        baseName = StringUtils.truncate(baseName, MAX_NAME_LENGTH - extension.length());
        baseName = StringUtils.stripEnd(baseName, ". ");

        if (baseName.isEmpty()) {
            throw new InvalidArtifactException("filename must contain a name before its extension");
        }

        return baseName + extension;
    }

    @SuppressFBWarnings("EI")
    record Artifact(@Nullable String fileName, byte[] content) {
    }

    record CreateArtifactOutput(long id, String name, String downloadUrl, long sizeBytes) {
    }
}
