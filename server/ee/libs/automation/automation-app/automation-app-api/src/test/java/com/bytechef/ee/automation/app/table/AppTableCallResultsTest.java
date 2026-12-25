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
import java.math.BigInteger;
import java.sql.Date;
import java.sql.Time;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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

    @ParameterizedTest
    @CsvSource({
        "9007199254740992,9007199254740992", "-9007199254740992,-9007199254740992",
        "9007199254740994,9007199254740994", "9007199254740992.000,9007199254740992",
        "1E+16,10000000000000000", "-1E+16,-10000000000000000", "1.5E+20,150000000000000000000"
    })
    void testSendsAWholeNumberOutsideTheSafeRangeAsText(BigDecimal number, String text) {
        assertThat(AppTableCallResults.toJsonValue(number)).isEqualTo(text);
        assertThat(AppTableCallResults.toJsonValue(number.toBigIntegerExact())).isEqualTo(text);
        assertThat(AppTableCallResults.toJsonValue(number.doubleValue())).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(longs = {
        9007199254740991L, -9007199254740991L, 9007199254740990L, 0L, -1L
    })
    void testSendsAWholeNumberInsideTheSafeRangeAsANumber(long number) {
        assertThat(AppTableCallResults.toJsonValue(number)).isEqualTo(new BigDecimal(number));
        assertThat(AppTableCallResults.toJsonValue(new BigDecimal(number + ".000"))).isEqualTo(new BigDecimal(number));
        assertThat(AppTableCallResults.toJsonValue(BigInteger.valueOf(number))).isEqualTo(new BigDecimal(number));
        assertThat(AppTableCallResults.toJsonValue((double) number)).isEqualTo((double) number);
    }

    @Test
    void testSendsAWholeFloatOutsideTheSafeRangeAsText() {
        assertThat(AppTableCallResults.toJsonValue(1E16f)).isEqualTo("10000000000000000");
        assertThat(AppTableCallResults.toJsonValue(-1E16f)).isEqualTo("-10000000000000000");
        assertThat(AppTableCallResults.toJsonValue(12.5f)).isEqualTo(12.5f);
    }

    @Test
    void testKeepsNumbersWithAFraction() {
        assertThat(AppTableCallResults.toJsonValue(new BigDecimal("12.500"))).isEqualTo(new BigDecimal("12.5"));
        assertThat(AppTableCallResults.toJsonValue(new BigDecimal("-0.1"))).isEqualTo(new BigDecimal("-0.1"));
        assertThat(AppTableCallResults.toJsonValue(new BigDecimal("4503599627370495.5")))
            .isEqualTo(new BigDecimal("4503599627370495.5"));
        assertThat(AppTableCallResults.toJsonValue(new BigDecimal("9007199254740992.5")))
            .isEqualTo("9007199254740992.5");
        assertThat(AppTableCallResults.toJsonValue(12.5)).isEqualTo(12.5);
        assertThat(AppTableCallResults.toJsonValue(Double.POSITIVE_INFINITY)).isEqualTo(Double.POSITIVE_INFINITY);
        assertThat(AppTableCallResults.toJsonValue(Double.NaN)).isEqualTo(Double.NaN);
    }

    @Test
    void testSendsTheSameTextEverywhereInAnAnswer() {
        long number = 9007199254740992L;
        String text = "9007199254740992";

        Map<String, Object> linkedRow = Map.of("id", number, "label", "Acme", "values", Map.of("rank", number));
        Map<String, Object> linkedRowAnswer = Map.of("id", text, "label", "Acme", "values", Map.of("rank", text));

        assertThat(
            AppTableCallResults.toJsonValue(
                AppTableCallResults.toJson(
                    new AppTablePageDTO(
                        List.of(Map.of("id", number, "amount", new BigDecimal("1E+16"), "customer", linkedRow)),
                        number))))
                            .isEqualTo(
                                Map.of(
                                    "rows",
                                    List.of(
                                        Map.of(
                                            "id", text, "amount", "10000000000000000", "customer", linkedRowAnswer)),
                                    "total", text));
        assertThat(
            AppTableCallResults.toJsonValue(
                AppTableCallResults.toJson(new AppTableOptionsDTO(List.of(linkedRow), false))))
                    .isEqualTo(Map.of("options", List.of(linkedRowAnswer), "isTruncated", false));
        assertThat(
            AppTableCallResults.toJsonValue(
                AppTableCallResults.toJson(
                    new AppTableSummaryDTO(
                        List.of(
                            new Group(
                                Map.of("customer", new LinkKey(number, "Acme"), "rank", new BigDecimal(number)),
                                Map.of("sum", new BigDecimal("-9007199254740992"), "rows", number))),
                        false, "UTC"))))
                            .isEqualTo(
                                Map.of(
                                    "groups",
                                    List.of(
                                        Map.of(
                                            "keys",
                                            Map.of("customer", Map.of("id", text, "label", "Acme"), "rank", text),
                                            "values", Map.of("sum", "-" + text, "rows", text))),
                                    "isTruncated", false, "timeZone", "UTC"));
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
