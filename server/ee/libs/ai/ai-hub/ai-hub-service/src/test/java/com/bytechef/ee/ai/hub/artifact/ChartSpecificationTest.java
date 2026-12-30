/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.artifact.exception.InvalidArtifactException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ChartSpecificationTest {

    private static final List<Map<String, Object>> ROWS = List.of(
        Map.of("month", "Jan", "revenue", 10, "costs", 4.5), Map.of("month", "Feb", "revenue", -3));

    @ParameterizedTest
    @ValueSource(strings = {
        "area", "bar", "line"
    })
    void testToJsonWritesASeriesChart(String type) {
        ChartSpecification chartSpecification = new ChartSpecification(
            type, "Sales", "month", List.of("revenue", "costs"), "ignored", "ignored", ROWS);

        Map<String, Object> chart = JsonUtils.readMap(chartSpecification.toJson(), Object.class);

        assertThat(chart).containsOnlyKeys("data", "title", "type", "xKey", "yKeys")
            .containsEntry("type", type)
            .containsEntry("title", "Sales")
            .containsEntry("xKey", "month")
            .containsEntry("yKeys", List.of("revenue", "costs"))
            .containsEntry("data", ROWS);
    }

    @Test
    void testToJsonWritesAPieChart() {
        List<Map<String, Object>> rows = List.of(Map.of("name", "A", "share", 3), Map.of("name", "B", "share", 1));

        ChartSpecification chartSpecification = new ChartSpecification(
            "pie", null, "ignored", List.of("ignored"), "name", "share", rows);

        assertThat(JsonUtils.readMap(chartSpecification.toJson())).containsOnlyKeys(
            "data", "labelKey", "type", "valueKey");
    }

    @Test
    void testToJsonAllowsAMissingValue() {
        Map<String, Object> row = new HashMap<>();

        row.put("month", "Mar");
        row.put("revenue", null);

        ChartSpecification chartSpecification = series(List.of("revenue"), List.of(ROWS.getFirst(), row));

        Map<String, Object> chart = JsonUtils.readMap(chartSpecification.toJson(), Object.class);

        assertThat(chart).containsEntry("data", List.of(Map.of("month", "Jan", "revenue", 10), row));
    }

    @Test
    void testToJsonKeepsOnlyTheColumnsOfTheChart() {
        List<Map<String, Object>> rows = List.of(
            Map.of("month", "Jan", "revenue", 10, "unused", Map.of("nested", List.of(1))));

        assertThat(readData(series(List.of("revenue"), rows))).isEqualTo(
            List.of(Map.of("month", "Jan", "revenue", 10)));
        assertThat(readData(pie(rows))).isEqualTo(List.of(Map.of("month", "Jan", "revenue", 10)));
    }

    @Test
    void testToJsonAcceptsTheLimits() {
        Map<String, Object> row = new HashMap<>();
        List<String> yKeys = IntStream.range(0, 8)
            .mapToObj(index -> "series" + index)
            .toList();

        row.put("month", "Jan");
        row.put("revenue", 1);

        for (String yKey : yKeys) {
            row.put(yKey, 1);
        }

        assertThat(readData(series(yKeys, Collections.nCopies(1000, row)))).hasSize(1000);
        assertThat(readData(pie(Collections.nCopies(50, row)))).hasSize(50);
    }

    @Test
    void testToJsonRejectsAPieThatCannotBeDrawn() {
        Map<String, Object> row = new HashMap<>();

        row.put("month", "Feb");
        row.put("revenue", null);

        assertRejected(
            pie(List.of(Map.of("month", "Jan", "revenue", 10), row)),
            "A pie chart needs a number in 'revenue' of every row");
        assertRejected(
            pie(List.of(Map.of("month", "Jan", "revenue", 0))),
            "The values of 'revenue' must add up to a finite number above 0");
        assertRejected(
            pie(Collections.nCopies(2, Map.of("month", "Jan", "revenue", Double.MAX_VALUE))),
            "The values of 'revenue' must add up to a finite number above 0");
    }

    @Test
    void testToJsonRejectsAWrongType() {
        assertRejected(
            new ChartSpecification(null, null, "month", List.of("revenue"), null, null, ROWS),
            "type must be one of area, bar, line, pie");
        assertRejected(
            new ChartSpecification("radar", null, "month", List.of("revenue"), null, null, ROWS),
            "type must be one of area, bar, line, pie");
    }

    @Test
    void testToJsonRejectsMissingData() {
        assertRejected(series(List.of("revenue"), null), "data must contain at least one row");
        assertRejected(series(List.of("revenue"), List.of()), "data must contain at least one row");
        assertRejected(
            series(List.of("revenue"), Collections.singletonList(null)), "Each row of data must be an object");
    }

    @Test
    void testToJsonRejectsMissingKeys() {
        assertRejected(
            new ChartSpecification("bar", null, null, List.of("revenue"), null, null, ROWS), "xKey is required");
        assertRejected(
            new ChartSpecification("bar", null, "week", List.of("revenue"), null, null, ROWS),
            "xKey 'week' is not a column of data");
        assertRejected(series(null, ROWS), "yKeys must contain at least one column of data");
        assertRejected(series(List.of(), ROWS), "yKeys must contain at least one column of data");
        assertRejected(series(Arrays.asList("revenue", null), ROWS), "yKeys is required");
        assertRejected(series(List.of("profit"), ROWS), "yKeys 'profit' is not a column of data");
        assertRejected(series(List.of("revenue", "revenue"), ROWS), "yKeys contains 'revenue' twice");
        assertRejected(
            new ChartSpecification("pie", null, null, null, null, "revenue", ROWS), "labelKey is required");
        assertRejected(
            new ChartSpecification("pie", null, null, null, "month", null, ROWS), "valueKey is required");
    }

    @Test
    void testToJsonRejectsValuesThatCannotBeDrawn() {
        assertRejected(
            series(List.of("revenue"), List.of(Map.of("month", "Jan", "revenue", "10"))),
            "Every value of 'revenue' must be a number or null, not a text");
        assertRejected(
            series(List.of("revenue"), List.of(Map.of("month", "Jan", "revenue", Double.POSITIVE_INFINITY))),
            "Every value of 'revenue' must be a number or null, not a text");
        assertRejected(
            series(List.of("revenue"), List.of(Map.of("month", List.of("Jan"), "revenue", 10))),
            "Every value of 'month' must be a text or a number");
        assertRejected(
            new ChartSpecification("pie", null, null, null, "month", "revenue", ROWS),
            "A pie chart cannot show the negative values of 'revenue'");
    }

    @Test
    void testToJsonRejectsTooManyParts() {
        Map<String, Object> row = ROWS.getFirst();
        List<String> yKeys = IntStream.range(0, 9)
            .mapToObj(index -> "series" + index)
            .toList();

        assertRejected(
            series(List.of("revenue"), Collections.nCopies(1001, row)), "A chart can have at most 1000 rows of data");
        assertRejected(series(yKeys, ROWS), "A chart can have at most 8 yKeys");
        assertRejected(
            new ChartSpecification("pie", null, null, null, "month", "revenue", Collections.nCopies(51, row)),
            "A pie chart can have at most 50 rows of data");
    }

    private static void assertRejected(ChartSpecification chartSpecification, String message) {
        assertThatThrownBy(chartSpecification::toJson)
            .isInstanceOf(InvalidArtifactException.class)
            .hasMessage(message);
    }

    private static ChartSpecification pie(List<Map<String, Object>> rows) {
        return new ChartSpecification("pie", null, null, null, "month", "revenue", rows);
    }

    private static List<?> readData(ChartSpecification chartSpecification) {
        Map<String, Object> chart = JsonUtils.readMap(chartSpecification.toJson(), Object.class);

        return (List<?>) chart.get("data");
    }

    private static ChartSpecification series(List<String> yKeys, List<Map<String, Object>> rows) {
        return new ChartSpecification("bar", null, "month", yKeys, null, null, rows);
    }
}
