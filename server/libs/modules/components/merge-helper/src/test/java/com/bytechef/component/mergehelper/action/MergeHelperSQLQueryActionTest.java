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

package com.bytechef.component.mergehelper.action;

import static com.bytechef.component.mergehelper.constant.MergeHelperConstants.INPUTS;
import static com.bytechef.component.mergehelper.constant.MergeHelperConstants.SQL_QUERY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivona Pavela
 */
class MergeHelperSQLQueryActionTest {

    private final Context context = mock(Context.class);

    @Test
    void testPerformJoinTwoInputs() {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(
                INPUTS, List.of(
                    Map.of("tableName", "input1", "value", List.of(Map.of("id", 1, "name", "Alice"))),
                    Map.of("tableName", "input2", "value", List.of(Map.of("user_id", 1, "amount", 100)))),
                SQL_QUERY,
                "SELECT i1.name, i2.amount FROM input1 i1 JOIN input2 i2 ON i1.id = i2.user_id"));

        List<Map<String, Object>> result = MergeHelperSQLQueryAction.perform(
            mockedParameters, mockedParameters, context);

        assertEquals(List.of(Map.of("name", "Alice", "amount", 100)), result);
    }

    @Test
    void testPerformSingleInput() {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(
                INPUTS, List.of(
                    Map.of("tableName", "input1", "value", List.of(Map.of("id", 1, "value", "test")))),
                SQL_QUERY,
                "SELECT * FROM input1"));

        List<Map<String, Object>> result = MergeHelperSQLQueryAction.perform(
            mockedParameters, mockedParameters, context);

        assertEquals(List.of(Map.of("value", "test", "id", 1)), result);
    }

    @Test
    void testPerformMultipleRows() {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(
                INPUTS, List.of(
                    Map.of("tableName", "input1", "value", List.of(
                        Map.of("id", 1, "name", "Alice"),
                        Map.of("id", 2, "name", "Bob"))),
                    Map.of("tableName", "input2", "value", List.of(
                        Map.of("user_id", 1, "amount", 100),
                        Map.of("user_id", 2, "amount", 200)))),
                SQL_QUERY,
                "SELECT i1.name, i2.amount FROM input1 i1 JOIN input2 i2 ON i1.id = i2.user_id ORDER BY i1.id"));

        List<Map<String, Object>> result = MergeHelperSQLQueryAction.perform(
            mockedParameters, mockedParameters, context);

        assertEquals(List.of(Map.of("name", "Alice", "amount", 100), Map.of("name", "Bob", "amount", 200)), result);
    }

    @Test
    void testPerformUnionQuery() {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(
                INPUTS, List.of(
                    Map.of("tableName", "input1", "value", List.of(Map.of("id", 1))),
                    Map.of("tableName", "input2", "value", List.of(Map.of("id", 2)))),
                SQL_QUERY,
                "SELECT * FROM input1 UNION ALL SELECT * FROM input2"));

        List<Map<String, Object>> result = MergeHelperSQLQueryAction.perform(
            mockedParameters, mockedParameters, context);

        assertEquals(2, result.size());

        Map<String, Object> firstRow = result.get(0);

        assertEquals(1, firstRow.get("id"));

        Map<String, Object> secondRow = result.get(1);

        assertEquals(2, secondRow.get("id"));
    }

    @Test
    void testInvalidSqlThrowsException() {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(
                INPUTS, List.of(
                    Map.of("tableName", "input1", "value", List.of(Map.of("id", 1)))),
                SQL_QUERY,
                "SELECT * FROM non_existing_table"));

        assertThrows(
            RuntimeException.class,
            () -> MergeHelperSQLQueryAction.perform(mockedParameters, mockedParameters, context));
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "SELECT content FROM read_text('%s')",
            "SELECT content FROM read_blob('%s')",
            "SELECT * FROM read_csv('%s')",
            "SELECT * FROM read_csv_auto('%s')",
            "SELECT * FROM sniff_csv('%s')",
            "SELECT * FROM '%s'",
            "SELECT * FROM glob('%s')",
            "SELECT 1; SELECT content FROM read_text('%s')",
            "SELECT 1; SET enable_external_access = true; SELECT content FROM read_text('%s')"
        })
    void testPerformQueryCannotReadFiles(String query, @TempDir Path directory) throws IOException {
        Path path = directory.resolve("secret.csv");

        Files.writeString(path, "id,name\n1,secret\n");

        assertExternalAccessDenied(query.formatted(path));
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "SELECT 1; COPY (SELECT 1) TO '%s'",
            "SELECT 1; ATTACH '%s' AS other",
            "SELECT 1; EXPORT DATABASE '%s'"
        })
    void testPerformQueryCannotWriteFiles(String query, @TempDir Path directory) {
        Path path = directory.resolve("output");

        assertExternalAccessDenied(query.formatted(path));

        assertFalse(Files.exists(path));
    }

    @Test
    void testPerformQueryCannotChangeConfiguration() {
        assertExternalAccessDenied("SELECT 1; SET threads = 1");
    }

    private void assertExternalAccessDenied(String query) {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(
                INPUTS, List.of(Map.of("tableName", "input1", "value", List.of(Map.of("id", 1)))),
                SQL_QUERY, query));

        RuntimeException runtimeException = assertThrows(
            RuntimeException.class,
            () -> MergeHelperSQLQueryAction.perform(mockedParameters, mockedParameters, context));

        String message = runtimeException.getMessage();

        assertTrue(
            message.contains("disabled") || message.contains("Cannot access") || message.contains("Cannot change") ||
                message.contains("locked"),
            message);
    }
}
