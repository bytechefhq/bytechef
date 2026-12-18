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

package com.bytechef.automation.datasync.tool;

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.DATA_STREAM_COMPONENT_NAME;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.DATA_STREAM_COMPONENT_VERSION;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireSideKind;

import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class SearchDataSyncOperationsToolCallback
    extends AbstractDataSyncToolCallback<SearchDataSyncOperationsToolCallback.SearchDataSyncOperationsInput> {

    static final String TOOL_NAME = "searchDataSyncOperations";

    private static final String DESCRIPTION = """
        Search the operations a Data Sync can read from (kind SOURCE) or write to (kind DESTINATION). Call it before
        setDataSyncElement: only these operations work, a component's ordinary actions do not. query is a few words
        naming the system (for example "airtable" or "csv file"); omit it to list the first operations. Returns a
        JSON array of at most 25 matches, best first; an empty array means that no operation fits that side. Each
        match has componentName, componentVersion, operationName, title, description and connectionRequired. Pass
        the first three unchanged to setDataSyncElement, and read the operation's parameters with getClusterElement
        (componentName, and operationName as clusterElementName).""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "kind": {"type": "string", "enum": ["SOURCE", "DESTINATION"], "description": "Side of the Data Sync"},
                "query": {"type": "string", "description": "Words naming the system or the operation"}
            },
            "required": ["kind"]
        }""";

    private static final int MAX_RESULTS = 25;

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ComponentDefinitionService componentDefinitionService;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    SearchDataSyncOperationsToolCallback(
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, SearchDataSyncOperationsInput.class);

        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentDefinitionService = componentDefinitionService;
    }

    @Override
    protected Object execute(SearchDataSyncOperationsInput input, @Nullable ToolContext toolContext) {
        Kind kind = requireSideKind(input.kind());
        List<String> queryWords = toQueryWords(input.query());

        List<ClusterElementDefinition> clusterElementDefinitions =
            clusterElementDefinitionService.getRootClusterElementDefinitions(
                DATA_STREAM_COMPONENT_NAME, DATA_STREAM_COMPONENT_VERSION, kind.name());

        return clusterElementDefinitions.stream()
            .map(definition -> new ScoredDefinition(definition, score(definition, queryWords)))
            .filter(scoredDefinition -> queryWords.isEmpty() || scoredDefinition.score() > 0)
            .sorted(Comparator.comparingInt(ScoredDefinition::score)
                .reversed())
            .limit(MAX_RESULTS)
            .map(scoredDefinition -> toOperation(scoredDefinition.definition()))
            .toList();
    }

    private static int score(ClusterElementDefinition definition, List<String> queryWords) {
        String text = String.join(
            " ", definition.getComponentName(), definition.getName(), Objects.toString(definition.getTitle(), ""),
            Objects.toString(definition.getDescription(), ""));

        String searchableText = text.toLowerCase(Locale.ROOT);

        int score = 0;

        for (String queryWord : queryWords) {
            if (searchableText.contains(queryWord)) {
                score++;
            }
        }

        return score;
    }

    private DataSyncOperation toOperation(ClusterElementDefinition definition) {
        boolean connectionRequired = componentDefinitionService
            .fetchComponentDefinition(definition.getComponentName(), definition.getComponentVersion())
            .map(ComponentDefinition::isConnectionRequired)
            .orElse(false);

        return new DataSyncOperation(
            definition.getComponentName(), definition.getComponentVersion(), definition.getName(),
            definition.getTitle(), definition.getDescription(), connectionRequired);
    }

    private static List<String> toQueryWords(@Nullable String query) {
        if (StringUtils.isBlank(query)) {
            return List.of();
        }

        String lowerCaseQuery = query.toLowerCase(Locale.ROOT);

        List<String> queryWords = Arrays.stream(lowerCaseQuery.split("[^\\p{L}\\p{N}]+"))
            .filter(word -> word.length() > 1)
            .toList();

        if (queryWords.isEmpty()) {
            throw new IllegalArgumentException(
                "query '" + query + "' has no searchable word; name the system, or omit query to list operations");
        }

        return queryWords;
    }

    record DataSyncOperation(
        String componentName, int componentVersion, String operationName, @Nullable String title,
        @Nullable String description, boolean connectionRequired) {
    }

    private record ScoredDefinition(ClusterElementDefinition definition, int score) {
    }

    record SearchDataSyncOperationsInput(@Nullable Kind kind, @Nullable String query) {
    }
}
