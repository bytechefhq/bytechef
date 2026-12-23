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

import static com.bytechef.automation.datasync.tool.DataSyncToolFixtures.operation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class SearchDataSyncOperationsToolCallbackTest {

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final ComponentDefinitionService componentDefinitionService = mock(ComponentDefinitionService.class);
    private final SearchDataSyncOperationsToolCallback toolCallback = new SearchDataSyncOperationsToolCallback(
        clusterElementDefinitionService, componentDefinitionService);

    @BeforeEach
    void beforeEach() {
        List<ClusterElementDefinition> sources = List.of(
            operation("csvFile", "reader", "Read CSV file", "Reads rows from a CSV file."),
            operation("postgresql", "reader", "Read table rows", "Reads rows from a table."));
        List<ClusterElementDefinition> destinations = List.of(operation("airtable", "writer", "Write records", null));

        when(clusterElementDefinitionService.getRootClusterElementDefinitions("dataStream", 1, "SOURCE"))
            .thenReturn(sources);
        when(clusterElementDefinitionService.getRootClusterElementDefinitions("dataStream", 1, "DESTINATION"))
            .thenReturn(destinations);

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.isConnectionRequired()).thenReturn(true);
        when(componentDefinitionService.fetchComponentDefinition("postgresql", 1))
            .thenReturn(Optional.of(componentDefinition));
    }

    @Test
    void testCallReturnsTheMatchingOperationsWithTheirConnectionNeed() {
        JsonNode result = new JsonMapper().readTree(
            toolCallback.call("{\"kind\": \"SOURCE\", \"query\": \"PostgreSQL\"}"));

        assertThat(result.size()).isEqualTo(1);

        JsonNode operation = result.get(0);

        assertThat(operation.get("componentName")
            .asString()).isEqualTo("postgresql");
        assertThat(operation.get("componentVersion")
            .asInt()).isEqualTo(1);
        assertThat(operation.get("operationName")
            .asString()).isEqualTo("reader");
        assertThat(operation.get("connectionRequired")
            .asBoolean()).isTrue();
    }

    @Test
    void testCallPutsTheBestMatchFirst() {
        JsonNode result = new JsonMapper().readTree(
            toolCallback.call("{\"kind\": \"SOURCE\", \"query\": \"read rows\"}"));

        assertThat(result.size()).isEqualTo(2);
        assertThat(result.at("/0/componentName")
            .asString()).isEqualTo("postgresql");
    }

    @Test
    void testCallDoesNotMatchAPartOfAWord() {
        assertThat(toolCallback.call("{\"kind\": \"DESTINATION\", \"query\": \"table\"}")).isEqualTo("[]");
    }

    @Test
    void testCallFindsPostgresqlByItsShortName() {
        assertThat(toolCallback.call("{\"kind\": \"SOURCE\", \"query\": \"postgres\"}"))
            .contains("postgresql")
            .doesNotContain("csvFile");
    }

    @Test
    void testCallFindsTheSqlDatabases() {
        assertThat(toolCallback.call("{\"kind\": \"SOURCE\", \"query\": \"sql\"}"))
            .contains("postgresql")
            .doesNotContain("csvFile");
    }

    @Test
    void testCallFindsAnOperationByAPartOfTheComponentNameAndAnUnknownWord() {
        List<ClusterElementDefinition> sources = List.of(
            operation("csvFile", "reader", "Read CSV file", "Reads rows from a CSV file."),
            operation("oracleSql", "reader", "Read table rows", "Reads rows from a table."));

        when(clusterElementDefinitionService.getRootClusterElementDefinitions("dataStream", 1, "SOURCE"))
            .thenReturn(sources);

        assertThat(toolCallback.call("{\"kind\": \"SOURCE\", \"query\": \"oracle database\"}"))
            .contains("oracleSql")
            .doesNotContain("csvFile");
    }

    @Test
    void testCallListsOnlyTheOperationsOfTheRequestedSideWithoutAQuery() {
        assertThat(toolCallback.call("{\"kind\": \"DESTINATION\"}"))
            .contains("airtable")
            .doesNotContain("csvFile", "postgresql");

        verify(clusterElementDefinitionService, never())
            .getRootClusterElementDefinitions("dataStream", 1, "SOURCE");
    }

    @Test
    void testCallRefusesAQueryWithoutASearchableWord() {
        assertThat(toolCallback.call("{\"kind\": \"SOURCE\", \"query\": \"- x\"}"))
            .contains("error", "query")
            .doesNotContain("csvFile");
    }

    @Test
    void testCallReturnsNothingForAQueryInAnotherScriptThatMatchesNothing() {
        assertThat(toolCallback.call("{\"kind\": \"SOURCE\", \"query\": \"таблица\"}")).isEqualTo("[]");
    }

    @Test
    void testCallRequiresTheKind() {
        assertThat(toolCallback.call("{}")).contains("kind is required");
    }
}
