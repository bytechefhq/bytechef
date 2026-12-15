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

package com.bytechef.platform.component.jdbc.datastream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.datastream.ExecutionContext;
import com.bytechef.component.definition.datastream.FieldDefinition;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.jdbc.constant.JdbcConstants;
import com.bytechef.platform.component.jdbc.operation.config.JdbcOperationIntTestConfiguration;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = JdbcOperationIntTestConfiguration.class)
public class JdbcItemReaderIntTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JdbcConnectionDetails jdbcConnectionDetails;

    private Parameters connectionParameters;
    private Parameters inputParameters;
    private ClusterElementContext clusterContext;
    private Context context;
    private ExecutionContext executionContext;

    @BeforeEach
    public void beforeEach() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS test_reader;");
        jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.execute(
            """
                    CREATE TABLE test_reader (
                        id          INTEGER PRIMARY KEY,
                        name        VARCHAR(256) NOT NULL,
                        amount      DECIMAL(10,2),
                        active      BOOLEAN,
                        created_at  TIMESTAMP
                    );
                    INSERT INTO test_reader VALUES(1, 'name1', 100.50, true, '2024-01-01 10:00:00');
                    INSERT INTO test_reader VALUES(2, 'name2', 200.75, false, '2024-01-02 11:00:00');
                """);

        connectionParameters = ParametersFactory.create(
            Map.of(
                JdbcConstants.HOST, "", JdbcConstants.DATABASE, "",
                JdbcConstants.USERNAME, jdbcConnectionDetails.getUsername(),
                JdbcConstants.PASSWORD, jdbcConnectionDetails.getPassword()));
        inputParameters = mock(Parameters.class);
        clusterContext = mock(ClusterElementContext.class);
        context = mock(Context.class);
        executionContext = mock(ExecutionContext.class);

        when(inputParameters.getString(eq("schema"), eq("public"))).thenReturn("public");
        when(inputParameters.getRequiredString(eq("table"))).thenReturn("test_reader");
    }

    @Test
    public void testGetFieldsReturnsColumnMetadata() {
        JdbcItemReader reader = createItemReader();

        List<FieldDefinition> fields = reader.getFields(inputParameters, connectionParameters, clusterContext);

        assertThat(fields).hasSize(5);

        FieldDefinition idField = fields.stream()
            .filter(field -> "id".equals(field.name()))
            .findFirst()
            .orElseThrow();

        assertThat(idField.type()).isEqualTo(Integer.class);

        FieldDefinition nameField = fields.stream()
            .filter(field -> "name".equals(field.name()))
            .findFirst()
            .orElseThrow();

        assertThat(nameField.type()).isEqualTo(String.class);

        FieldDefinition amountField = fields.stream()
            .filter(field -> "amount".equals(field.name()))
            .findFirst()
            .orElseThrow();

        assertThat(amountField.type()).isEqualTo(BigDecimal.class);

        FieldDefinition activeField = fields.stream()
            .filter(field -> "active".equals(field.name()))
            .findFirst()
            .orElseThrow();

        assertThat(activeField.type()).isEqualTo(Boolean.class);

        FieldDefinition createdAtField = fields.stream()
            .filter(field -> "created_at".equals(field.name()))
            .findFirst()
            .orElseThrow();

        assertThat(createdAtField.type()).isEqualTo(LocalDateTime.class);
    }

    @Test
    public void testGetFieldsResolvesTableNameLikeTheQueryDoes() {
        JdbcItemReader reader = createItemReader();

        List<FieldDefinition> fields = reader.getFields(
            ParametersFactory.create(Map.of(JdbcConstants.TABLE, "TEST_READER")), connectionParameters,
            clusterContext);

        assertThat(fields).extracting(FieldDefinition::name)
            .containsExactly("id", "name", "amount", "active", "created_at");
    }

    @Test
    public void testReadReturnsRowData() {
        JdbcItemReader reader = createItemReader();

        when(inputParameters.getString(eq("condition"))).thenReturn(null);
        when(inputParameters.getString(eq("orderBy"))).thenReturn("id");
        when(inputParameters.getString(eq("orderDirection"), eq("ASC"))).thenReturn("ASC");

        reader.open(inputParameters, connectionParameters, context, executionContext);

        Map<String, Object> row1 = reader.read();

        assertThat(row1).isNotNull();
        assertThat(row1.get("id")).isEqualTo(1);
        assertThat(row1.get("name")).isEqualTo("name1");

        Map<String, Object> row2 = reader.read();

        assertThat(row2).isNotNull();
        assertThat(row2.get("id")).isEqualTo(2);
        assertThat(row2.get("name")).isEqualTo("name2");

        Map<String, Object> row3 = reader.read();

        assertThat(row3).isNull();

        reader.close();
    }

    @Test
    public void testReadWithCondition() {
        JdbcItemReader reader = createItemReader();

        when(inputParameters.getString(eq("condition"))).thenReturn("id = 2");
        when(inputParameters.getString(eq("orderBy"))).thenReturn(null);
        when(inputParameters.getString(eq("orderDirection"), eq("ASC"))).thenReturn("ASC");

        reader.open(inputParameters, connectionParameters, context, executionContext);

        Map<String, Object> row = reader.read();

        assertThat(row).isNotNull();
        assertThat(row.get("id")).isEqualTo(2);
        assertThat(row.get("name")).isEqualTo("name2");

        assertThat(reader.read()).isNull();

        reader.close();
    }

    @Test
    public void testReadWithOrderByDescending() {
        JdbcItemReader reader = createItemReader();

        when(inputParameters.getString(eq("condition"))).thenReturn(null);
        when(inputParameters.getString(eq("orderBy"))).thenReturn("id");
        when(inputParameters.getString(eq("orderDirection"), eq("ASC"))).thenReturn("DESC");

        reader.open(inputParameters, connectionParameters, context, executionContext);

        Map<String, Object> row1 = reader.read();

        assertThat(row1).isNotNull();
        assertThat(row1.get("id")).isEqualTo(2);

        Map<String, Object> row2 = reader.read();

        assertThat(row2).isNotNull();
        assertThat(row2.get("id")).isEqualTo(1);

        reader.close();
    }

    @Test
    public void testReadStreamsRowsWithoutLoadingWholeResult() {
        jdbcTemplate.execute(
            "CREATE OR REPLACE VIEW test_reader_stream AS SELECT i AS id, 1 / (CASE WHEN i > " +
                (2 * JdbcItemReader.FETCH_SIZE) + " THEN 0 ELSE 1 END) AS one FROM generate_series(1, " +
                (3 * JdbcItemReader.FETCH_SIZE) + ") AS i");

        JdbcItemReader reader = createItemReader();

        reader.open(
            ParametersFactory.create(Map.of(JdbcConstants.TABLE, "test_reader_stream")), connectionParameters,
            context, executionContext);

        try {
            for (int i = 1; i <= JdbcItemReader.FETCH_SIZE; i++) {
                Map<String, Object> row = reader.read();

                assertThat(row.get("id")).isEqualTo(i);
            }
        } finally {
            reader.close();
        }
    }

    private JdbcItemReader createItemReader() {
        return new JdbcItemReader(jdbcConnectionDetails.getJdbcUrl(), "org.postgresql.Driver");
    }
}
