/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.artifact.Presentation.Slide;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class CreatePresentationToolCallback extends AbstractCreateArtifactToolCallback {

    static final String MIME_TYPE = "application/vnd.openxmlformats-officedocument.presentationml.presentation";

    private static final String DESCRIPTION = """
        Create a PowerPoint presentation (.pptx) in the user's workspace files. Each slide has a title and up to 20 \
        plain text bullets, no pictures or tables. A title adds a title slide in front. A change needs a new file.""";

    private static final Pattern EXTENSION_PATTERN = Pattern.compile("\\.pptx$", Pattern.CASE_INSENSITIVE);

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "filename": {"type": "string", "description": "e.g. 'pitch.pptx'"},
                "title": {"type": "string", "description": "Text of the title slide"},
                "slides": {
                    "type": "array",
                    "items": {
                        "type": "object",
                        "properties": {
                            "title": {"type": "string"},
                            "bullets": {"type": "array", "items": {"type": "string"}}
                        },
                        "required": ["title", "bullets"]
                    }
                }
            },
            "required": ["filename", "slides"]
        }""";

    public CreatePresentationToolCallback(
        AssetFileFacade assetFileFacade, @Nullable ToolArtifactRecorder toolArtifactRecorder) {

        super(
            ToolDefinition.builder()
                .name("createPresentation")
                .description(DESCRIPTION)
                .inputSchema(INPUT_SCHEMA)
                .build(),
            ".pptx", EXTENSION_PATTERN, MIME_TYPE, AiHubChatArtifactType.BINARY_FILE, assetFileFacade,
            toolArtifactRecorder);
    }

    @Override
    Artifact createArtifact(String toolInput) {
        CreatePresentationInput input = JsonUtils.read(toolInput, CreatePresentationInput.class);

        return new Artifact(input.filename(), PptxRenderer.render(new Presentation(input.title(), input.slides())));
    }

    record CreatePresentationInput(
        @Nullable String filename, @Nullable String title, @Nullable List<@Nullable Slide> slides) {
    }
}
