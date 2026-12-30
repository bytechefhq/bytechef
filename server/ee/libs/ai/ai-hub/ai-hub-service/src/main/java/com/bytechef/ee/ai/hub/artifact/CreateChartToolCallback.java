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
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class CreateChartToolCallback extends AbstractCreateArtifactToolCallback {

    static final String MIME_TYPE = "application/json";

    private static final String DESCRIPTION = """
        Create a chart file (.chart.json) in the user's workspace files; ByteChef draws it in the file's tab. Give \
        data as rows. A bar, line or area chart needs xKey and yKeys, a pie chart needs labelKey and valueKey. \
        Values must be numbers, not formatted text. Limits: 1000 rows, 8 yKeys, 50 pie rows.""";

    private static final Pattern EXTENSION_PATTERN =
        Pattern.compile("(\\.chart(-\\d+)*)?\\.json$|\\.chart$", Pattern.CASE_INSENSITIVE);

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "filename": {"type": "string", "description": "e.g. 'sales.chart.json'"},
                "type": {"type": "string", "enum": ["area", "bar", "line", "pie"]},
                "title": {"type": "string"},
                "data": {
                    "type": "array",
                    "description": "e.g. [{\\"month\\": \\"Jan\\", \\"revenue\\": 1200}]",
                    "items": {"type": "object"}
                },
                "xKey": {"type": "string", "description": "Column of the horizontal axis"},
                "yKeys": {
                    "type": "array", "items": {"type": "string"}, "description": "Number columns, one series each"
                },
                "labelKey": {"type": "string", "description": "Pie only: column of the slice names"},
                "valueKey": {"type": "string", "description": "Pie only: number column"}
            },
            "required": ["filename", "type", "data"]
        }""";

    public CreateChartToolCallback(
        AssetFileFacade assetFileFacade, @Nullable ToolArtifactRecorder toolArtifactRecorder) {

        super(
            ToolDefinition.builder()
                .name("createChart")
                .description(DESCRIPTION)
                .inputSchema(INPUT_SCHEMA)
                .build(),
            ".chart.json", EXTENSION_PATTERN, MIME_TYPE, AiHubChatArtifactType.FILE, assetFileFacade,
            toolArtifactRecorder);
    }

    @Override
    Artifact createArtifact(String toolInput) {
        CreateChartInput input = JsonUtils.read(toolInput, CreateChartInput.class);

        ChartSpecification chartSpecification = new ChartSpecification(
            input.type(), input.title(), input.xKey(), input.yKeys(), input.labelKey(), input.valueKey(), input.data());

        String json = chartSpecification.toJson();

        return new Artifact(input.filename(), json.getBytes(StandardCharsets.UTF_8));
    }

    record CreateChartInput(
        @Nullable String filename, @Nullable String type, @Nullable String title,
        @Nullable List<@Nullable Map<String, Object>> data, @Nullable String xKey,
        @Nullable List<@Nullable String> yKeys, @Nullable String labelKey, @Nullable String valueKey) {
    }
}
