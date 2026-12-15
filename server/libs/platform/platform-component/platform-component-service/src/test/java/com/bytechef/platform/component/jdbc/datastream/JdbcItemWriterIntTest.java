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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.datastream.ExecutionContext;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.jdbc.constant.JdbcConstants;
import com.bytechef.platform.component.jdbc.operation.config.JdbcOperationIntTestConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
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
public class JdbcItemWriterIntTest {

    @Autowired
    private JdbcConnectionDetails jdbcConnectionDetails;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    public void beforeEach() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS test_writer");
        jdbcTemplate.execute(
            """
                CREATE TABLE test_writer (
                    name        TEXT DEFAULT 'unknown',
                    age         INTEGER,
                    balance     DECIMAL(10,2),
                    active      BOOLEAN,
                    starts_at   TIME,
                    external_id UUID,
                    document    JSONB,
                    "Full Name" TEXT
                )
                """);
    }

    @Test
    public void testWriteConvertsStringsToColumnTypes() throws Exception {
        write(
            List.of(),
            List.of(
                Map.of(
                    "name", "Ana", "age", "41", "balance", "10.50", "active", "true", "starts_at", "10:11:12",
                    "external_id", "f3b4b9fa-8d7d-4faa-b94a-e3d282f67d27"),
                Map.of("name", "", "age", "", "balance", " ", "active", "false")));

        assertThat(getRows("name, age, balance::text, active, starts_at::text, external_id::text"))
            .containsExactly("(Ana,41,10.50,t,10:11:12,f3b4b9fa-8d7d-4faa-b94a-e3d282f67d27)", "(\"\",,,f,,)");
    }

    @Test
    public void testWriteStoresNestedValueAsJson() throws Exception {
        write(List.of(), List.of(Map.of("document", Map.of("tags", List.of("a", "b")), "name", List.of(1, 2))));

        assertThat(getRows("document->'tags'->>1, name")).containsExactly("(b,\"[1,2]\")");
    }

    @Test
    public void testWriteLeavesOutColumnsNoRecordFills() throws Exception {
        write(List.of("name", "age"), List.of(Map.of("age", 41, "other", "ignored")));

        assertThat(getRows("name, age")).containsExactly("(unknown,41)");
    }

    @Test
    public void testWriteFillsMissingFieldWithNull() throws Exception {
        write(List.of("name", "age"), List.of(Map.of("name", "Ana", "age", 41), Map.of("name", "Ivo")));

        assertThat(getRows("name, age")).containsExactly("(Ana,41)", "(Ivo,)");
    }

    @Test
    public void testWriteAcceptsColumnNameWithSpace() throws Exception {
        write(List.of("Full Name"), List.of(Map.of("Full Name", "Ana Anić")));

        assertThat(getRows("\"Full Name\", 1")).containsExactly("(\"Ana Anić\",1)");
    }

    @Test
    public void testWriteFailsWhenNoColumnIsFilled() {
        assertThatThrownBy(() -> write(List.of("age"), List.of(Map.of("years", 41))))
            .hasMessageContaining("years");

        assertThat(getRows("name, age")).isEmpty();
    }

    @SuppressFBWarnings(
        value = "SQL_INJECTION_SPRING_JDBC", justification = "The expressions are constants of this test")
    private List<String> getRows(String expressions) {
        return jdbcTemplate.queryForList("SELECT ROW(" + expressions + ")::text FROM test_writer", String.class);
    }

    private void write(List<String> columnNames, List<Map<String, Object>> items) throws Exception {
        List<Map<String, String>> columns = columnNames.stream()
            .map(columnName -> Map.of(JdbcConstants.NAME, columnName, JdbcConstants.TYPE, "STRING"))
            .toList();
        Parameters inputParameters = ParametersFactory.create(
            Map.of(JdbcConstants.TABLE, "test_writer", JdbcConstants.COLUMNS, columns));
        Parameters connectionParameters = ParametersFactory.create(
            Map.of(
                JdbcConstants.HOST, "", JdbcConstants.DATABASE, "", JdbcConstants.USERNAME,
                jdbcConnectionDetails.getUsername(), JdbcConstants.PASSWORD, jdbcConnectionDetails.getPassword()));

        JdbcItemWriter jdbcItemWriter = new JdbcItemWriter(
            jdbcConnectionDetails.getJdbcUrl(), "org.postgresql.Driver");

        jdbcItemWriter.open(inputParameters, connectionParameters, mock(Context.class), mock(ExecutionContext.class));

        try {
            jdbcItemWriter.write(items);
        } finally {
            jdbcItemWriter.close();
        }
    }
}
