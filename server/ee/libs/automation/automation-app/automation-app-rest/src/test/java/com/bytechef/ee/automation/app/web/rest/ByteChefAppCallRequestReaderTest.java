/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.config.ApplicationProperties;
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
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppCallRequestReaderTest {

    private static final int MAX_REQUEST_BYTES = 1000;

    @Test
    @Timeout(value = 10, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void testStopsReadingABodyThatDoesNotEnd() throws IOException {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        bytechefHosting.setMaxRequestBytes(MAX_REQUEST_BYTES);

        ByteChefAppCallRequestReader byteChefAppCallRequestReader = new ByteChefAppCallRequestReader(
            applicationProperties, JsonMapper.shared());

        try (EndlessInputStream endlessInputStream = new EndlessInputStream()) {
            assertThatExceptionOfType(ConfigurationException.class)
                .isThrownBy(() -> byteChefAppCallRequestReader.read(endlessInputStream))
                .satisfies(
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_CALL_TOO_LARGE.getErrorKey()));

            assertThat(endlessInputStream.byteCount).isEqualTo(MAX_REQUEST_BYTES + 1);
        }
    }

    @Test
    void testReadsEveryFieldOfASummary() {
        ByteChefAppCallRequest byteChefAppCallRequest = read(
            "{\"conditions\":[[{\"column\":\"status\",\"operation\":\"EQUALS\",\"value\":\"Waiting\"}]]," +
                "\"groupBy\":[{\"column\":\"created\",\"unit\":\"MONTH\"},{\"column\":\"status\"}]," +
                "\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}," +
                "{\"name\":\"total\",\"function\":\"SUM\",\"column\":\"amount\"}]," +
                "\"sorts\":[{\"column\":\"total\",\"direction\":\"DESC\"}],\"limit\":20," +
                "\"timeZone\":\"Europe/Zagreb\"}");

        assertThat(byteChefAppCallRequest).isEqualTo(
            new ByteChefAppCallRequest.SummarizeRows(
                "requests",
                new AppTableSummaryQueryDTO(
                    List.of(List.of(new DataTableRowFilter("status", DataTableRowFilter.Operation.EQUALS, "Waiting"))),
                    List.of(new GroupColumn("created", Unit.MONTH), new GroupColumn("status", null)),
                    List.of(
                        new Measure("rows", Function.COUNT, null), new Measure("total", Function.SUM, "amount")),
                    List.of(new DataTableRowSort("total", DataTableRowSort.Direction.DESC)), 20, "Europe/Zagreb")));
    }

    @ParameterizedTest
    @CsvSource({
        "'', 100", "'\"limit\":501,', 501"
    })
    void testReadsASummaryWithOnlyItsMeasures(String limit, int expectedLimit) {
        ByteChefAppCallRequest byteChefAppCallRequest = read(
            "{%s\"measures\":[{\"name\":\"rows\",\"function\":\"COUNT\"}]}".formatted(limit));

        assertThat(byteChefAppCallRequest).isEqualTo(
            new ByteChefAppCallRequest.SummarizeRows(
                "requests",
                new AppTableSummaryQueryDTO(
                    List.of(), List.of(), List.of(new Measure("rows", Function.COUNT, null)), List.of(), expectedLimit,
                    null)));
    }

    @ParameterizedTest
    @CsvSource(quoteCharacter = '`', nullValues = "null", value = {
        "``, null, 50, 0", "`,\"search\":\"mit\",\"limit\":20,\"offset\":40`, mit, 20, 40",
        "`,\"search\":null`, null, 50, 0", "`,\"search\":\"\"`, ``, 50, 0", "`,\"limit\":0,\"offset\":-1`, null, 0, -1"
    })
    void testReadsEveryFieldOfOptions(String fields, @Nullable String search, int limit, int offset) {
        ByteChefAppCallRequest byteChefAppCallRequest = readBody(
            "{\"method\":\"options\",\"key\":\"requests\",\"column\":\"customer\"%s}".formatted(fields));

        assertThat(byteChefAppCallRequest).isEqualTo(
            new ByteChefAppCallRequest.ListOptions("requests", "customer", search, limit, offset));
    }

    private static ByteChefAppCallRequest read(String query) {
        return readBody("{\"method\":\"summarize\",\"key\":\"requests\",\"query\":" + query + "}");
    }

    private static ByteChefAppCallRequest readBody(String body) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        bytechefHosting.setMaxRequestBytes(MAX_REQUEST_BYTES);

        ByteChefAppCallRequestReader byteChefAppCallRequestReader = new ByteChefAppCallRequestReader(
            applicationProperties, JsonMapper.shared());

        return byteChefAppCallRequestReader.read(new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    private static final class EndlessInputStream extends InputStream {

        private static final long MAX_BYTE_COUNT = 100_000_000;

        private long byteCount;

        @Override
        public int read() {
            if (byteCount == MAX_BYTE_COUNT) {
                return -1;
            }

            byteCount++;

            return ' ';
        }
    }
}
