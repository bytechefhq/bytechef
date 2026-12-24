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

package com.bytechef.platform.data.table.execution.domain;

import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record DataTableRowSummary(
    List<GroupColumn> groupColumns, List<Measure> measures, List<DataTableRowSort> sorts, int limit, ZoneId timeZone) {

    private static final int MAX_GROUP_COLUMNS = 2;
    private static final int MAX_LIMIT = 500;
    private static final int MAX_MEASURE_NAME_LENGTH = 100;
    private static final int MAX_MEASURES = 5;

    public DataTableRowSummary {
        Objects.requireNonNull(timeZone, "timeZone must not be null");

        groupColumns = List.copyOf(groupColumns);
        measures = List.copyOf(measures);
        sorts = List.copyOf(sorts);

        if (groupColumns.size() > MAX_GROUP_COLUMNS) {
            throw new IllegalArgumentException(
                "A summary has at most %d group columns, got %d".formatted(MAX_GROUP_COLUMNS, groupColumns.size()));
        }

        if (measures.isEmpty() || measures.size() > MAX_MEASURES) {
            throw new IllegalArgumentException(
                "A summary needs 1 to %d measures, got %d".formatted(MAX_MEASURES, measures.size()));
        }

        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException(
                "The limit of a summary must be from 1 to %d, got %d".formatted(MAX_LIMIT, limit));
        }

        Set<String> names = new HashSet<>();

        for (GroupColumn groupColumn : groupColumns) {
            if (!names.add(toKey(groupColumn.column()))) {
                throw new IllegalArgumentException(
                    "Group column '%s' is given twice".formatted(groupColumn.column()));
            }
        }

        for (Measure measure : measures) {
            if (!names.add(toKey(measure.name()))) {
                throw new IllegalArgumentException(
                    "Measure '%s' has the name of another measure or of a group column".formatted(measure.name()));
            }
        }

        Set<String> sortNames = new HashSet<>();

        for (DataTableRowSort sort : sorts) {
            String sortName = toKey(sort.column());

            if (!names.contains(sortName)) {
                throw new IllegalArgumentException(
                    "Sort '%s' names neither a group column nor a measure".formatted(sort.column()));
            }

            if (!sortNames.add(sortName)) {
                throw new IllegalArgumentException("Sort '%s' is given twice".formatted(sort.column()));
            }
        }
    }

    private static String toKey(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    public record GroupColumn(String column, @Nullable Unit unit, @Nullable String labelColumn) {

        public GroupColumn {
            Objects.requireNonNull(column, "column must not be null");

            if (column.isBlank()) {
                throw new IllegalArgumentException("The column of a group must not be blank");
            }

            if (labelColumn != null && labelColumn.isBlank()) {
                throw new IllegalArgumentException(
                    "The label column of group column '%s' must not be blank".formatted(column));
            }
        }

        public GroupColumn(String column, @Nullable Unit unit) {
            this(column, unit, null);
        }
    }

    public record Measure(String name, Function function, @Nullable String column) {

        public Measure {
            Objects.requireNonNull(name, "name must not be null");
            Objects.requireNonNull(function, "function must not be null");

            if (name.isBlank()) {
                throw new IllegalArgumentException("The name of a %s measure must not be blank".formatted(function));
            }

            if (name.length() > MAX_MEASURE_NAME_LENGTH) {
                throw new IllegalArgumentException(
                    "The name of measure '%s' is longer than %d characters".formatted(name, MAX_MEASURE_NAME_LENGTH));
            }

            if (function == Function.COUNT && column != null) {
                throw new IllegalArgumentException(
                    "Measure '%s' counts rows and takes no column, got '%s'".formatted(name, column));
            }

            if (function != Function.COUNT && (column == null || column.isBlank())) {
                throw new IllegalArgumentException(
                    "Measure '%s' needs a column for the function %s".formatted(name, function));
            }
        }
    }

    public enum Function {

        AVERAGE,
        COUNT,
        MAXIMUM,
        MINIMUM,
        SUM
    }

    public enum Unit {

        DAY,
        WEEK,
        MONTH,
        QUARTER,
        YEAR
    }
}
