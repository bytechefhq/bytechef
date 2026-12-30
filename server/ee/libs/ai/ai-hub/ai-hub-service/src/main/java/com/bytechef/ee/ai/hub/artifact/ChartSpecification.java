/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.artifact;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.artifact.exception.InvalidArtifactException;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record ChartSpecification(
    @Nullable String type, @Nullable String title, @Nullable String xKey, @Nullable List<@Nullable String> yKeys,
    @Nullable String labelKey, @Nullable String valueKey, @Nullable List<@Nullable Map<String, Object>> data) {

    static final int MAX_ROWS = 1000;
    static final int MAX_SERIES = 8;
    static final int MAX_SLICES = 50;

    private static final String PIE_TYPE = "pie";
    private static final Set<String> SERIES_TYPES = Set.of("area", "bar", "line");

    String toJson() {
        boolean pie = PIE_TYPE.equals(type);

        if (!pie && (type == null || !SERIES_TYPES.contains(type))) {
            throw new InvalidArtifactException("type must be one of area, bar, line, pie");
        }

        if (data == null || data.isEmpty()) {
            throw new InvalidArtifactException("data must contain at least one row");
        }

        for (Map<String, Object> row : data) {
            if (row == null) {
                throw new InvalidArtifactException("Each row of data must be an object");
            }
        }

        ChartSpecification chartSpecification;

        if (pie) {
            validatePie(data);

            chartSpecification = new ChartSpecification(type, title, null, null, labelKey, valueKey,
                keepColumns(data, List.of(labelKey, valueKey)));
        } else {
            validateSeries(data);

            List<String> columns = new ArrayList<>(yKeys);

            columns.add(xKey);

            chartSpecification = new ChartSpecification(
                type, title, xKey, yKeys, null, null, keepColumns(data, columns));
        }

        return JsonUtils.writeWithDefaultPrettyPrinter(chartSpecification);
    }

    private static List<Map<String, Object>> keepColumns(List<Map<String, Object>> rows, List<String> columns) {
        List<Map<String, Object>> keptRows = new ArrayList<>();

        for (Map<String, Object> row : rows) {
            Map<String, Object> keptRow = new LinkedHashMap<>(row);

            Set<String> keptColumns = keptRow.keySet();

            keptColumns.retainAll(columns);

            keptRows.add(keptRow);
        }

        return keptRows;
    }

    private static void requireColumn(List<Map<String, Object>> rows, String propertyName, @Nullable String key) {
        if (StringUtils.isBlank(key)) {
            throw new InvalidArtifactException(propertyName + " is required");
        }

        for (Map<String, Object> row : rows) {
            if (row.get(key) != null) {
                return;
            }
        }

        throw new InvalidArtifactException(propertyName + " '" + key + "' is not a column of data");
    }

    private static void requireLabels(List<Map<String, Object>> rows, String key) {
        for (Map<String, Object> row : rows) {
            Object value = row.get(key);

            if (value instanceof Map || value instanceof List) {
                throw new InvalidArtifactException("Every value of '" + key + "' must be a text or a number");
            }
        }
    }

    private static void requireNumbers(List<Map<String, Object>> rows, String key) {
        for (Map<String, Object> row : rows) {
            Object value = row.get(key);

            if (value == null) {
                continue;
            }

            if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue())) {
                throw new InvalidArtifactException(
                    "Every value of '" + key + "' must be a number or null, not a text");
            }
        }
    }

    private void validatePie(List<Map<String, Object>> rows) {
        if (rows.size() > MAX_SLICES) {
            throw new InvalidArtifactException("A pie chart can have at most " + MAX_SLICES + " rows of data");
        }

        requireColumn(rows, "labelKey", labelKey);
        requireColumn(rows, "valueKey", valueKey);
        requireLabels(rows, labelKey);
        requireNumbers(rows, valueKey);

        double sum = 0;

        for (Map<String, Object> row : rows) {
            if (!(row.get(valueKey) instanceof Number number)) {
                throw new InvalidArtifactException("A pie chart needs a number in '" + valueKey + "' of every row");
            }

            if (number.doubleValue() < 0) {
                throw new InvalidArtifactException(
                    "A pie chart cannot show the negative values of '" + valueKey + "'");
            }

            sum += number.doubleValue();
        }

        if (sum <= 0 || !Double.isFinite(sum)) {
            throw new InvalidArtifactException(
                "The values of '" + valueKey + "' must add up to a finite number above 0");
        }
    }

    private void validateSeries(List<Map<String, Object>> rows) {
        if (rows.size() > MAX_ROWS) {
            throw new InvalidArtifactException("A chart can have at most " + MAX_ROWS + " rows of data");
        }

        requireColumn(rows, "xKey", xKey);
        requireLabels(rows, xKey);

        if (yKeys == null || yKeys.isEmpty()) {
            throw new InvalidArtifactException("yKeys must contain at least one column of data");
        }

        if (yKeys.size() > MAX_SERIES) {
            throw new InvalidArtifactException("A chart can have at most " + MAX_SERIES + " yKeys");
        }

        Set<String> uniqueKeys = new HashSet<>();

        for (String yKey : yKeys) {
            requireColumn(rows, "yKeys", yKey);
            requireNumbers(rows, yKey);

            if (!uniqueKeys.add(yKey)) {
                throw new InvalidArtifactException("yKeys contains '" + yKey + "' twice");
            }
        }
    }
}
