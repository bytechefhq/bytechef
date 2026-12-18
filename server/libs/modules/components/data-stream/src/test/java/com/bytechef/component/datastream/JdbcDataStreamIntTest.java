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

package com.bytechef.component.datastream;

import static com.bytechef.component.definition.datastream.ItemReader.SOURCE;
import static com.bytechef.component.definition.datastream.ItemWriter.DESTINATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.datastream.action.DataStreamStreamAction;
import com.bytechef.component.datastream.action.definition.DataStreamStreamActionDefinition;
import com.bytechef.component.datastream.batch.InMemoryBatchJobFactory;
import com.bytechef.component.datastream.listener.DataStreamJobExecutionListener;
import com.bytechef.component.definition.ActionDefinition.BasePerformFunction;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.postgresql.PostgreSQLJdbcComponentHandler;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.jdbc.handler.JdbcComponentHandlerImpl;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class JdbcDataStreamIntTest {

    private static final int ROW_COUNT = 25;

    private static final PostgreSQLContainer<?> POSTGRESQL_CONTAINER = new PostgreSQLContainer<>("postgres:16-alpine");

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private JdbcTemplate jdbcTemplate;

    @BeforeAll
    static void beforeAll() {
        POSTGRESQL_CONTAINER.start();
    }

    @AfterAll
    static void afterAll() {
        POSTGRESQL_CONTAINER.stop();
    }

    @BeforeEach
    void beforeEach() {
        JdbcComponentHandlerImpl jdbcComponentHandler = new JdbcComponentHandlerImpl(
            new PostgreSQLJdbcComponentHandler().getJdbcComponentDefinition());

        ComponentDefinition componentDefinition = jdbcComponentHandler.getDefinition();

        when(clusterElementDefinitionService.getClusterElement(anyString(), anyInt(), anyString()))
            .thenAnswer(invocation -> getClusterElement(componentDefinition, invocation.getArgument(2)));

        jdbcTemplate = new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRESQL_CONTAINER.getJdbcUrl(), POSTGRESQL_CONTAINER.getUsername(),
                POSTGRESQL_CONTAINER.getPassword()));

        jdbcTemplate.execute("DROP TABLE IF EXISTS contact_source");
        jdbcTemplate.execute("DROP TABLE IF EXISTS contact_destination");

        jdbcTemplate.execute(
            "CREATE TABLE contact_source (id INTEGER PRIMARY KEY, name TEXT, amount DECIMAL(10, 2), " +
                "active BOOLEAN, created_at TIMESTAMP)");
        jdbcTemplate.execute("CREATE TABLE contact_destination (LIKE contact_source INCLUDING ALL)");
        jdbcTemplate.update(
            "INSERT INTO contact_source SELECT i, 'name' || i, i + 0.25, i % 2 = 0, " +
                "TIMESTAMP '2026-01-01 10:00:00' + i * INTERVAL '1 day' FROM generate_series(1, ?) AS i",
            ROW_COUNT);
    }

    @Test
    void testStreamCopiesTableRows() throws Exception {
        stream(Map.of("schema", "public", "table", "contact_source"));

        assertThat(getDestinationRows()).hasSize(ROW_COUNT)
            .isEqualTo(jdbcTemplate.queryForList("SELECT * FROM contact_source ORDER BY id"));
    }

    @Test
    void testStreamAppliesCondition() throws Exception {
        stream(Map.of("schema", "public", "table", "contact_source", "condition", "active AND id > 20"));

        assertThat(getDestinationRows()).extracting(row -> row.get("id"))
            .containsExactly(22, 24);
    }

    @Test
    void testStreamCopiesUuidTimeAndJsonValues() throws Exception {
        jdbcTemplate.execute("DROP TABLE IF EXISTS typed_source");
        jdbcTemplate.execute("DROP TABLE IF EXISTS typed_destination");
        jdbcTemplate.execute(
            "CREATE TABLE typed_source AS SELECT gen_random_uuid() AS id, TIME '10:11:12' AS starts_at, " +
                "'{\"a\": 1}'::jsonb AS document, now() AS seen_at");
        jdbcTemplate.execute("CREATE TABLE typed_destination (LIKE typed_source)");

        stream(
            Map.of("schema", "public", "table", "typed_source"),
            Map.of(
                "schema", "public", "table", "typed_destination", "columns",
                List.of(
                    Map.of("name", "id", "type", "STRING"), Map.of("name", "starts_at", "type", "TIME"),
                    Map.of("name", "document", "type", "OBJECT"), Map.of("name", "seen_at", "type", "DATE_TIME"))));

        assertThat(jdbcTemplate.queryForList("SELECT * FROM typed_destination"))
            .isEqualTo(jdbcTemplate.queryForList("SELECT * FROM typed_source"));
    }

    @Test
    void testStreamWithoutColumnsWritesEveryField() throws Exception {
        stream(
            Map.of("schema", "public", "table", "contact_source"),
            Map.of("schema", "public", "table", "contact_destination"));

        assertThat(getDestinationRows())
            .isEqualTo(jdbcTemplate.queryForList("SELECT * FROM contact_source ORDER BY id"));
    }

    @Test
    void testStreamFailureReportsDatabaseError() {
        assertThatThrownBy(() -> stream(Map.of("schema", "public", "table", "missing_source")))
            .isInstanceOf(ProviderException.class)
            .hasMessageContaining("relation \"public.missing_source\" does not exist")
            .hasMessageNotContaining("tenant")
            .hasMessageNotContaining("delegate");
    }

    private void stream(Map<String, ?> sourceParameters) throws Exception {
        List<Map<String, String>> columns = List.of(
            Map.of("name", "id", "type", "INTEGER"), Map.of("name", "name", "type", "STRING"),
            Map.of("name", "amount", "type", "NUMBER"), Map.of("name", "active", "type", "BOOLEAN"),
            Map.of("name", "created_at", "type", "DATE_TIME"));

        stream(sourceParameters, Map.of("schema", "public", "table", "contact_destination", "columns", columns));
    }

    @SuppressWarnings("removal")
    private void stream(Map<String, ?> sourceParameters, Map<String, ?> destinationParameters) throws Exception {
        InMemoryBatchJobFactory inMemoryBatchJobFactory = new InMemoryBatchJobFactory(
            clusterElementDefinitionService, mock(ContextFactory.class), new DataStreamJobExecutionListener());

        DataStreamStreamActionDefinition actionDefinition = DataStreamStreamAction.of(
            mock(Job.class), mock(JobLauncher.class), inMemoryBatchJobFactory);

        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.isEditorEnvironment()).thenReturn(true);

        Map<String, Object> clusterElements = Map.of(
            SOURCE.key(),
            Map.of("name", "source_1", "type", "postgresql/v1/reader", "parameters", sourceParameters),
            DESTINATION.key(),
            Map.of(
                "name", "destination_1", "type", "postgresql/v1/writer", "parameters", destinationParameters));

        ComponentConnection componentConnection = new ComponentConnection(
            "postgresql", 1, 1,
            Map.of(
                "host", POSTGRESQL_CONTAINER.getHost(), "port", POSTGRESQL_CONTAINER.getFirstMappedPort(),
                "database", POSTGRESQL_CONTAINER.getDatabaseName(), "username", POSTGRESQL_CONTAINER.getUsername(),
                "password", POSTGRESQL_CONTAINER.getPassword()),
            null);

        BasePerformFunction performFunction = actionDefinition.getPerform()
            .orElseThrow();

        ((MultipleConnectionsPerformFunction) performFunction).apply(
            ParametersFactory.create(Map.of()),
            Map.of("source_1", componentConnection, "destination_1", componentConnection),
            ParametersFactory.create(Map.of("clusterElements", clusterElements)), actionContext);
    }

    private List<Map<String, Object>> getDestinationRows() {
        return jdbcTemplate.queryForList("SELECT * FROM contact_destination ORDER BY id");
    }

    private static Object getClusterElement(ComponentDefinition componentDefinition, String clusterElementName) {
        List<ClusterElementDefinition<?>> clusterElementDefinitions = componentDefinition.getClusterElements();

        return clusterElementDefinitions.stream()
            .filter(clusterElementDefinition -> clusterElementName.equals(clusterElementDefinition.getName()))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("No cluster element " + clusterElementName))
            .getElement();
    }
}
