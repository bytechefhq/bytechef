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

package com.bytechef.platform.data.table.execution.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.bytechef.platform.data.table.config.DataTableIntTestConfiguration;
import com.bytechef.platform.data.table.config.DataTableIntTestUtils;
import com.bytechef.platform.data.table.configuration.exception.DataTableException;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter.Operation;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTableIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class DataTableRowNumberValuesIntTest {

    private static final long ENVIRONMENT_ID = 0;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private DataTableRowService dataTableRowService;

    @Autowired
    private DataTableService dataTableService;

    private long pricesId;

    private long rowId;

    @AfterEach
    void afterEach() {
        DataTableIntTestUtils.dropAll(new JdbcTemplate(dataSource));
    }

    @BeforeEach
    void beforeEach() {
        DataTableIntTestUtils.dropAll(new JdbcTemplate(dataSource));

        pricesId = dataTableService.createTable(
            null, "prices", null,
            List.of(
                new ColumnSpec("price", ColumnType.NUMBER), new ColumnSpec("quantity", ColumnType.INTEGER),
                new ColumnSpec("due", ColumnType.DATE)),
            ENVIRONMENT_ID);

        DataTableRow dataTableRow = dataTableRowService.insertRow(
            pricesId, Map.of("price", "1.5", "quantity", 5), "first", ENVIRONMENT_ID);

        rowId = dataTableRow.id();
    }

    @ParameterizedTest
    @MethodSource("valuesOutOfRange")
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testWritesRefuseNumbersThatTheColumnCannotHold(Object value) {
        Map<String, Object> values = Map.of("price", value);

        assertRefused("price", () -> dataTableRowService.insertRow(pricesId, values, ENVIRONMENT_ID));
        assertRefused("price", () -> dataTableRowService.insertRows(pricesId, List.of(values), ENVIRONMENT_ID));
        assertRefused("price", () -> dataTableRowService.updateRow(pricesId, rowId, values, ENVIRONMENT_ID));
        assertRefused(
            "price",
            () -> dataTableRowService.updateRows(
                pricesId, conditions("quantity", Operation.EQUALS, 5), values, ENVIRONMENT_ID));
        assertRefused("price", () -> dataTableRowService.upsertRow(pricesId, "first", values, ENVIRONMENT_ID));
        assertRefused(
            "price", () -> dataTableRowService.importCsv(pricesId, "price\n" + value + "\n", ENVIRONMENT_ID));

        assertOnlyTheFirstRowIsStored();
    }

    @ParameterizedTest
    @MethodSource("valuesOutOfRange")
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testFiltersRefuseNumbersThatTheColumnCannotHold(Object value) {
        for (String columnName : List.of("price", "quantity", "id")) {
            assertRefused(columnName, () -> countRows(conditions(columnName, Operation.EQUALS, value)));
            assertRefused(columnName, () -> countRows(conditions(columnName, Operation.IN, List.of(1, value))));
            assertRefused(columnName, () -> countRows(conditions(columnName, Operation.BETWEEN, List.of(1, value))));
        }
    }

    @ParameterizedTest
    @MethodSource("valuesOutOfRange")
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testIntegerAndDateColumnsRefuseNumbersThatTheyCannotHold(Object value) {
        assertRefused(
            "quantity", () -> dataTableRowService.insertRow(pricesId, Map.of("quantity", value), ENVIRONMENT_ID));
        assertRefused("due", () -> dataTableRowService.insertRow(pricesId, Map.of("due", value), ENVIRONMENT_ID));

        assertOnlyTheFirstRowIsStored();
    }

    @ParameterizedTest
    @MethodSource("valuesOutOfRange")
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testLinkColumnsRefuseNumbersThatAreNoRowId(Object value) {
        long ordersId = dataTableService.createTable(
            null, "orders", null,
            List.of(new ColumnSpec("price", ColumnType.LINK, new LinkSpec(pricesId, LinkDeleteRule.CLEAR, null))),
            ENVIRONMENT_ID);

        assertThatExceptionOfType(DataTableException.class)
            .isThrownBy(() -> dataTableRowService.insertRow(ordersId, Map.of("price", value), ENVIRONMENT_ID))
            .satisfies(exception -> assertThat(exception.getMessage()).hasSizeLessThan(1200));
    }

    @ParameterizedTest
    @CsvSource({
        "99999999999999999999999999999.999999999, 99999999999999999999999999999.999999999",
        "-99999999999999999999999999999.999999999, -99999999999999999999999999999.999999999",
        "1e28, 10000000000000000000000000000", "12E+3, 12000", "+.5, 0.5", "0007.50, 7.5", "0e100, 0",
        "1.2345678905, 1.234567891", "-1.2345678905, -1.234567891", "1.2345678904, 1.234567890", "4.9E-324, 0"
    })
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testWritesStoreTextThatTheColumnHoldsRoundedToNineDecimals(String text, BigDecimal expectedNumber) {
        DataTableRow dataTableRow = dataTableRowService.insertRow(pricesId, Map.of("price", text), ENVIRONMENT_ID);

        Map<String, Object> values = dataTableRow.values();

        assertThat((BigDecimal) values.get("price")).isEqualByComparingTo(expectedNumber);
        assertThat(countRows(conditions("price", Operation.EQUALS, expectedNumber.toPlainString()))).isEqualTo(1);
    }

    @Test
    @Timeout(value = 5, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testFiltersCompareWithEveryDecimalThatWasSent() {
        assertThat(countRows(conditions("price", Operation.GREATER, "1.4999999999999"))).isEqualTo(1);
        assertThat(countRows(conditions("price", Operation.GREATER, "1.5000000000001"))).isZero();
        assertThat(countRows(conditions("price", Operation.EQUALS, "1.5000000000001"))).isZero();
        assertThat(countRows(conditions("id", Operation.EQUALS, rowId + ".0"))).isEqualTo(1);
    }

    static Stream<Object> valuesOutOfRange() {
        return Stream.of(
            "1e-100000000", "1e-1000000000", "1e262144", "1e1000000000", "9".repeat(30),
            "99999999999999999999999999999.9999999995", "1" + "0".repeat(1_000_000),
            "0." + "0".repeat(1_000_000) + "1", new BigDecimal("1e-100000000"), BigInteger.TEN.pow(29), 1e300);
    }

    private void assertOnlyTheFirstRowIsStored() {
        assertThat(countRows(DataTableRowConditions.matchAll())).isEqualTo(1);
        assertThat(countRows(conditions("price", Operation.EQUALS, 1.5))).isEqualTo(1);
    }

    private static void assertRefused(String columnName, ThrowingCallable throwingCallable) {
        assertThatIllegalArgumentException()
            .isThrownBy(throwingCallable)
            .withMessageContaining("for column '%s'".formatted(columnName))
            .satisfies(exception -> assertThat(exception.getMessage()).hasSizeLessThan(1200));
    }

    private static DataTableRowConditions conditions(String columnName, Operation operation, Object value) {
        return DataTableRowConditions.of(List.of(new DataTableRowFilter(columnName, operation, value)));
    }

    private long countRows(DataTableRowConditions conditions) {
        return dataTableRowService.countRows(pricesId, conditions, ENVIRONMENT_ID);
    }
}
