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
import com.bytechef.ee.ai.hub.artifact.WordDocument.Section;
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
public final class CreateWordDocumentToolCallback extends AbstractCreateArtifactToolCallback {

    static final String MIME_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private static final String DESCRIPTION = """
        Create a Word document (.docx) in the user's workspace files. It holds plain text: headings and paragraphs, \
        no tables, pictures or Markdown formatting. A change needs a new file.""";

    private static final Pattern EXTENSION_PATTERN = Pattern.compile("\\.docx$", Pattern.CASE_INSENSITIVE);

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "filename": {"type": "string", "description": "e.g. 'report.docx'"},
                "title": {"type": "string", "description": "Title at the top of the document"},
                "sections": {
                    "type": "array",
                    "items": {
                        "type": "object",
                        "properties": {
                            "heading": {"type": "string"},
                            "paragraphs": {"type": "array", "items": {"type": "string"}}
                        },
                        "required": ["paragraphs"]
                    }
                }
            },
            "required": ["filename", "sections"]
        }""";

    public CreateWordDocumentToolCallback(
        AssetFileFacade assetFileFacade, @Nullable ToolArtifactRecorder toolArtifactRecorder) {

        super(
            ToolDefinition.builder()
                .name("createWordDocument")
                .description(DESCRIPTION)
                .inputSchema(INPUT_SCHEMA)
                .build(),
            ".docx", EXTENSION_PATTERN, MIME_TYPE, AiHubChatArtifactType.BINARY_FILE, assetFileFacade,
            toolArtifactRecorder);
    }

    @Override
    Artifact createArtifact(String toolInput) {
        CreateWordDocumentInput input = JsonUtils.read(toolInput, CreateWordDocumentInput.class);

        return new Artifact(input.filename(), DocxRenderer.render(new WordDocument(input.title(), input.sections())));
    }

    record CreateWordDocumentInput(
        @Nullable String filename, @Nullable String title, @Nullable List<@Nullable Section> sections) {
    }
}
