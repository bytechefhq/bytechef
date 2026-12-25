/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Unit;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppTableCallReaderTest {

    private static final int MAX_REQUEST_BYTES = 1000;

    private final AppTableCallReader appTableCallReader = new AppTableCallReader(JsonMapper.shared());

    @Test
    void testReadsEveryFieldOfASummary() {
        AppTableSummaryQueryDTO appTableSummaryQueryDTO = readSummaryQuery(
            "{\"conditions\":[[{\"column\":\"status\",\"operation\":\"EQUALS\",\"value\":\"Waiting\"}]]," +
                "\"groupBy\":[{\"column\":\"created\",\"unit\":\"MONTH\"},{\"column\":\"status\"}]," +
                "\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}," +
                "{\"name\":\"total\",\"function\":\"SUM\",\"column\":\"amount\"}]," +
                "\"sorts\":[{\"column\":\"total\",\"direction\":\"DESC\"}],\"limit\":20," +
                "\"timeZone\":\"Europe/Zagreb\"}");

        assertThat(appTableSummaryQueryDTO).isEqualTo(
            new AppTableSummaryQueryDTO(
                List.of(List.of(new DataTableRowFilter("status", DataTableRowFilter.Operation.EQUALS, "Waiting"))),
                List.of(new GroupColumn("created", Unit.MONTH), new GroupColumn("status", null)),
                List.of(new Measure("rows", Function.COUNT, null), new Measure("total", Function.SUM, "amount")),
                List.of(new DataTableRowSort("total", DataTableRowSort.Direction.DESC)), 20, "Europe/Zagreb"));
    }

    @ParameterizedTest
    @CsvSource({
        "'', 100", "'\"limit\":501,', 501"
    })
    void testReadsASummaryWithOnlyItsMeasures(String limit, int expectedLimit) {
        AppTableSummaryQueryDTO appTableSummaryQueryDTO = readSummaryQuery(
            "{%s\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}]}".formatted(limit));

        assertThat(appTableSummaryQueryDTO).isEqualTo(
            new AppTableSummaryQueryDTO(
                List.of(), List.of(), List.of(new Measure("rows", Function.COUNT, null)), List.of(), expectedLimit,
                null));
    }

    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', nullValues = "null", value = {
        "``, null, 50, 0", "`,\"search\":\"mit\",\"limit\":20,\"offset\":40`, mit, 20, 40",
        "`,\"search\":null`, null, 50, 0", "`,\"search\":\"\"`, ``, 50, 0", "`,\"limit\":0,\"offset\":-1`, null, 0, -1"
    })
    void testReadsEveryFieldOfOptions(String fields, @Nullable String search, int limit, int offset) {
        AppTableCallReader.Options options = appTableCallReader.readOptions(
            toJsonNode("{\"column\":\"customer\"%s}".formatted(fields)));

        assertThat(options).isEqualTo(new AppTableCallReader.Options("customer", search, limit, offset));
    }

    @Test
    void testReadsNoQueryAsTheFirstFiftyRows() {
        assertThat(appTableCallReader.readQuery(null)).isEqualTo(new AppTableQueryDTO(List.of(), List.of(), 50, 0));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "conditions | [] | 21 | 'conditions' must have at most 20 groups",
        "sorts | {\"column\":\"a\",\"direction\":\"ASC\"} | 11 | 'sorts' must have at most 10 entries"
    })
    void testRefusesAQueryOverItsLimits(String name, String element, int count, String message) {
        String elements = String.join(",", Collections.nCopies(count, element));

        assertRefused(() -> appTableCallReader.readQuery(toJsonNode("{\"%s\":[%s]}".formatted(name, elements))),
            message);
    }

    @Test
    void testReadsTheValuesOfARow() {
        Map<String, Object> values = appTableCallReader.readValues(
            toJsonNode("{\"values\":{\"title\":\"Phone\",\"amount\":2}}"));

        assertThat(values).containsExactly(Map.entry("title", "Phone"), Map.entry("amount", 2));
    }

    @Test
    void testKeepsEveryDigitOfAWholeNumber() {
        assertThat(readNumbers("9007199254740993")).containsExactly(9007199254740993L, 9007199254740993L);
        assertThat(readNumbers("9223372036854775808")).containsExactly(
            new BigInteger("9223372036854775808"), new BigInteger("9223372036854775808"));
    }

    @Test
    void testReadsAFractionAsADoubleSoOnlyTextKeepsMoreDigits() {
        assertThat(readNumbers("1234567890.123456789")).containsExactly(1234567890.1234567, 1234567890.1234567);
        assertThat(readNumbers("\"1234567890.123456789\"")).containsExactly(
            "1234567890.123456789", "1234567890.123456789");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "7", "\"7\""
    })
    void testTakesARowIdAsANumberOrAsText(String rowId) {
        assertThat(appTableCallReader.toRowId(toJsonNode(rowId))).isEqualTo(7);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "+7", " 7", "7.0", "abc", "9223372036854775808"
    })
    void testRefusesTextThatIsNoRowId(String rowId) {
        assertRefused(() -> appTableCallReader.toRowId(rowId), "'rowId' must be a row id");
    }

    @Test
    void testRefusesAMissingRowId() {
        assertRefused(() -> appTableCallReader.toRowId((JsonNode) null), "'rowId' must be a row id");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "[] | The body must be a JSON object", "{ | The body is not valid JSON",
        "{\"a\":1,\"a\":2} | The body is not valid JSON", "{} {} | The body is not valid JSON"
    })
    void testRefusesABodyThatIsNoObject(String body, String message) {
        assertRefused(() -> readBody(body, MAX_REQUEST_BYTES), message);
    }

    @Test
    void testRefusesABodyOverTheGivenBytes() {
        assertThat(readBody("{}", 2)).isEqualTo(toJsonNode("{}"));

        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(() -> readBody("{ }", 2))
            .withMessage("The body exceeds 2 bytes")
            .satisfies(
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_CALL_TOO_LARGE.getErrorKey()));
    }

    private static void assertRefused(Runnable runnable, String message) {
        assertThatExceptionOfType(ConfigurationException.class)
            .isThrownBy(runnable::run)
            .withMessage(message)
            .satisfies(
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_CALL_INVALID.getErrorKey()));
    }

    private JsonNode readBody(String body, long maxRequestBytes) {
        return appTableCallReader.readBody(
            new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)), maxRequestBytes);
    }

    private List<Object> readNumbers(String number) {
        Map<String, Object> values = appTableCallReader.readValues(
            readBody("{\"values\":{\"amount\":%s}}".formatted(number), MAX_REQUEST_BYTES));

        AppTableQueryDTO appTableQueryDTO = appTableCallReader.readQuery(
            readBody(
                "{\"conditions\":[[{\"column\":\"amount\",\"operation\":\"EQUALS\",\"value\":%s}]]}".formatted(number),
                MAX_REQUEST_BYTES));

        List<List<DataTableRowFilter>> conditions = Objects.requireNonNull(appTableQueryDTO.conditions());

        List<DataTableRowFilter> filters = conditions.getFirst();

        DataTableRowFilter filter = filters.getFirst();

        return List.of(values.get("amount"), filter.value());
    }

    private AppTableSummaryQueryDTO readSummaryQuery(String query) {
        return appTableCallReader.readSummaryQuery(toJsonNode(query));
    }

    private static JsonNode toJsonNode(String json) {
        return JsonMapper.shared()
            .readTree(json);
    }
}
