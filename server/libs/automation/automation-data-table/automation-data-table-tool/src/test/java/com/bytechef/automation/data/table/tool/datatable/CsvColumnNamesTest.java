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

package com.bytechef.automation.data.table.tool.datatable;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.data.table.domain.ReservedColumns;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class CsvColumnNamesTest {

    @Test
    void testKeepsValidNamesInLowerCase() {
        assertThat(CsvColumnNames.toColumnNames(List.of("name", "firstName", "_internal", "total_2")))
            .containsExactly("name", "firstname", "_internal", "total_2");
    }

    @Test
    void testReplacesCharactersThatAreNotAllowed() {
        assertThat(
            CsvColumnNames.toColumnNames(List.of("Order No.", " city ", "Pri\u0107e", "2024 total", "\u540d\u524d")))
                .containsExactly("order_no", "city", "price", "_2024_total", "column_5");
    }

    @Test
    void testRenamesReservedNames() {
        assertThat(CsvColumnNames.toColumnNames(List.of("id", "External ID")))
            .containsExactly("source_id", "source_external_id");
    }

    @Test
    void testMakesNamesUniqueIgnoringCase() {
        assertThat(CsvColumnNames.toColumnNames(List.of("Total", "total", "total!", "total_2", "ID", "source_id")))
            .containsExactly("total", "total_2", "total_3", "total_2_2", "source_id", "source_id_2");
    }

    @Test
    void testKeepsLongNamesWithinTheDatabaseLimitAndUnique() {
        String header = "a".repeat(80);

        List<String> columnNames = CsvColumnNames.toColumnNames(List.of(header, header));

        assertThat(columnNames).containsExactly("a".repeat(63), "a".repeat(61) + "_2");
    }

    @Test
    void testEveryNameIsAccepted() {
        List<String> columnNames = CsvColumnNames.toColumnNames(
            List.of("id", "ID", "external_id", "e-mail", "100%", "%", "a b", "a  b", "\u0130d"));

        assertThat(columnNames)
            .allSatisfy(columnName -> {
                assertThat(columnName).matches("[a-z_][a-z0-9_]{0,62}");
                assertThat(ReservedColumns.isReserved(columnName)).isFalse();
            })
            .doesNotHaveDuplicates();
    }
}
