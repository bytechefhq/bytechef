/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.tool.componentrule;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SearchComponentToolsToolCallback implements ToolCallback {

    static final String TOOL_NAME = "searchComponentTools";

    private static final int MAX_RESULTS = 25;

    private static final String DESCRIPTION = """
        Find the component and tool a rule should govern. query is the service and what the tool does, e.g.
        "gmail send". Returns a JSON array of matches, best first, each with componentName, componentTitle,
        toolName, title and description. Use componentName and toolName unchanged in the other tools: a
        component's name often differs from its title (Gmail is googleMail). Read-only.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "query": {"type": "string", "description": "Words naming the service and what the tool does"}
            },
            "required": ["query"]
        }""";

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;
    private final JsonMapper jsonMapper = new JsonMapper();

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public SearchComponentToolsToolCallback(
        ComponentDefinitionService componentDefinitionService,
        ClusterElementDefinitionService clusterElementDefinitionService) {

        this.componentDefinitionService = componentDefinitionService;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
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
            SearchComponentToolsInput input = jsonMapper.readValue(toolInput, SearchComponentToolsInput.class);

            List<String> queryWords = toQueryWords(input.query());

            if (queryWords.isEmpty()) {
                return ToolErrors.toolError(jsonMapper, "query is required");
            }

            Map<String, String> componentTitles = getComponentTitles();

            List<ComponentTool> componentTools = clusterElementDefinitionService
                .getClusterElementDefinitionStubs(BaseToolFunction.TOOLS)
                .stream()
                .map(clusterElementDefinition -> toComponentTool(clusterElementDefinition, componentTitles))
                .distinct()
                .map(componentTool -> new ScoredComponentTool(componentTool, score(componentTool, queryWords)))
                .filter(scoredComponentTool -> scoredComponentTool.score() > 0)
                .sorted(
                    Comparator.comparingInt(ScoredComponentTool::score)
                        .reversed())
                .limit(MAX_RESULTS)
                .map(ScoredComponentTool::componentTool)
                .toList();

            return jsonMapper.writeValueAsString(componentTools);
        } catch (JacksonException exception) {
            return ToolErrors.toolError(jsonMapper, "Invalid tool input: " + exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(jsonMapper, SearchComponentToolsToolCallback.class, TOOL_NAME, exception);
        }
    }

    private Map<String, String> getComponentTitles() {
        Map<String, String> componentTitles = new HashMap<>();

        for (ComponentDefinition componentDefinition : componentDefinitionService.getComponentDefinitions()) {
            String title = componentDefinition.getTitle();

            if (title != null) {
                componentTitles.put(componentDefinition.getName(), title);
            }
        }

        return componentTitles;
    }

    private static int score(ComponentTool componentTool, List<String> queryWords) {
        String componentText = toSearchableText(componentTool.componentName(), componentTool.componentTitle());
        String toolText = toSearchableText(
            componentTool.toolName(), componentTool.title(), componentTool.description());

        int score = 0;

        for (String queryWord : queryWords) {
            if (componentText.contains(queryWord)) {
                score += 2;
            }

            if (toolText.contains(queryWord)) {
                score++;
            }
        }

        return score;
    }

    private static ComponentTool toComponentTool(
        ClusterElementDefinition clusterElementDefinition, Map<String, String> componentTitles) {

        String componentName = clusterElementDefinition.getComponentName();

        return new ComponentTool(
            componentName, componentTitles.get(componentName), clusterElementDefinition.getName(),
            clusterElementDefinition.getTitle(), clusterElementDefinition.getDescription());
    }

    private static List<String> toQueryWords(@Nullable String query) {
        if (query == null) {
            return List.of();
        }

        String lowerCaseQuery = query.toLowerCase(Locale.ROOT);

        return Arrays.stream(lowerCaseQuery.split("[^a-z0-9]+"))
            .filter(word -> word.length() > 1)
            .distinct()
            .toList();
    }

    private static String toSearchableText(@Nullable String... texts) {
        StringBuilder sb = new StringBuilder();

        for (String text : texts) {
            sb.append(Objects.toString(text, ""))
                .append(' ');
        }

        String searchableText = sb.toString();

        return searchableText.toLowerCase(Locale.ROOT);
    }

    private record ScoredComponentTool(ComponentTool componentTool, int score) {
    }

    public record ComponentTool(
        String componentName, @Nullable String componentTitle, String toolName, @Nullable String title,
        @Nullable String description) {
    }

    public record SearchComponentToolsInput(@Nullable String query) {
    }
}
