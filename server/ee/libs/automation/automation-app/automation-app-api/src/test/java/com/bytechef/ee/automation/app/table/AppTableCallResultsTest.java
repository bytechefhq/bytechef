/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.table;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.bytechef.ee.automation.app.dto.AppTableOptionsDTO;
import com.bytechef.ee.automation.app.dto.AppTablePageDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryDTO;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.LinkKey;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Time;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppTableCallResultsTest {

    @Test
    void testSendsDatesAndTimesAsIsoText() {
        assertThat(
            AppTableCallResults.toJsonValue(
                List.of(
                    Date.valueOf("2026-12-24"), LocalDate.of(2026, 12, 24), Time.valueOf("10:15:30"),
                    java.util.Date.from(Instant.parse("2026-12-24T10:15:30Z")))))
                        .isEqualTo(List.of("2026-12-24", "2026-12-24", "10:15:30", "2026-12-24T10:15:30Z"));
    }

    @Test
    void testSendsANumberThatJavaScriptCannotHoldAsText() {
        assertThat(AppTableCallResults.toJsonValue(Long.MAX_VALUE)).isEqualTo("9223372036854775807");
        assertThat(AppTableCallResults.toJsonValue(100L)).isEqualTo(new BigDecimal("100"));
        assertThat(AppTableCallResults.toJsonValue(null)).isNull();
    }

    @Test
    void testSendsALinkedRowAsItsIdAndLabel() {
        assertThat(AppTableCallResults.toJsonValue(new LinkKey(3, "Acme")))
            .isEqualTo(Map.of("id", new BigDecimal("3"), "label", "Acme"));
    }

    @Test
    void testRefusesAWholeRowOfTheRowService() {
        assertThatIllegalStateException()
            .isThrownBy(() -> AppTableCallResults.toJsonValue(new DataTableRow(9, Map.of())))
            .withMessage("The answer holds the whole data table row 9");
    }

    @Test
    void testAnswersAPage() {
        List<Map<String, Object>> rows = List.of(Map.of("id", 1L));

        Map<String, Object> page = AppTableCallResults.toJson(new AppTablePageDTO(rows, 41));

        assertThat(page).containsExactly(Map.entry("rows", rows), Map.entry("total", 41L));
    }

    @Test
    void testAnswersOptions() {
        List<Map<String, Object>> options = List.of(Map.of("id", 1L, "label", "Acme"));

        Map<String, Object> answer = AppTableCallResults.toJson(new AppTableOptionsDTO(options, true));

        assertThat(answer).containsExactly(Map.entry("options", options), Map.entry("isTruncated", true));
    }

    @Test
    void testAnswersASummary() {
        Map<String, Object> keys = Map.of("status", "Waiting");
        Map<String, Object> values = Map.of("rows", 2L);

        Map<String, Object> summary = AppTableCallResults.toJson(
            new AppTableSummaryDTO(List.of(new Group(keys, values)), false, "UTC"));

        assertThat(summary).containsExactly(
            Map.entry("groups", List.of(Map.of("keys", keys, "values", values))), Map.entry("isTruncated", false),
            Map.entry("timeZone", "UTC"));
    }
}
