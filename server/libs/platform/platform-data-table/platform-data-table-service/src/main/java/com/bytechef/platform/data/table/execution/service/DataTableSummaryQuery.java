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

import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.Group;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups.LinkKey;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Unit;
import com.bytechef.platform.data.table.execution.exception.DataTableColumnException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class DataTableSummaryQuery {

    private static final MathContext AVERAGE_MATH_CONTEXT = new MathContext(15);

    private static final Set<ColumnType> DATE_TYPES = EnumSet.of(ColumnType.DATE, ColumnType.DATE_TIME);

    private static final Set<ColumnType> LABEL_TYPES = EnumSet.of(ColumnType.STRING);

    private static final Set<ColumnType> LINK_TYPES = EnumSet.of(ColumnType.LINK);

    private static final Set<ColumnType> NUMBER_TYPES = EnumSet.of(ColumnType.NUMBER, ColumnType.INTEGER);

    private static final Set<ColumnType> ORDERED_TYPES = EnumSet.of(
        ColumnType.NUMBER, ColumnType.INTEGER, ColumnType.DATE, ColumnType.DATE_TIME);

    private final List<ColumnSpec> groupColumnSpecs = new ArrayList<>();
    private final boolean h2;
    private final List<String> innerColumns = new ArrayList<>();
    private final Set<String> linkAliases = new HashSet<>();
    private final Map<Integer, LinkLabel> linkLabels = new TreeMap<>();
    private final List<String> measureColumns = new ArrayList<>();
    private final DataTableRowSummary summary;
    private final List<String> zoneParameters = new ArrayList<>();

    DataTableSummaryQuery(
        List<ColumnSpec> columnSpecs, DataTableRowSummary summary, boolean h2,
        UnaryOperator<String> identifierEscaper, Function<LinkSpec, LinkedTable> linkedTableFunction) {

        this.h2 = h2;
        this.summary = summary;

        for (GroupColumn groupColumn : summary.groupColumns()) {
            addGroupColumn(columnSpecs, groupColumn, identifierEscaper, linkedTableFunction);
        }

        for (Measure measure : summary.measures()) {
            addMeasure(columnSpecs, measure, identifierEscaper);
        }

        if (innerColumns.isEmpty()) {
            innerColumns.add("1 AS r0");
        }
    }

    Group readGroup(ResultSet resultSet) throws SQLException {
        Map<String, @Nullable Object> keys = new LinkedHashMap<>();
        List<GroupColumn> groupColumns = summary.groupColumns();

        for (int index = 0; index < groupColumns.size(); index++) {
            GroupColumn groupColumn = groupColumns.get(index);
            ColumnSpec columnSpec = groupColumnSpecs.get(index);
            String alias = "k" + index;

            Object key = switch (columnSpec.type()) {
                case DATE, DATE_TIME -> resultSet.getObject(alias, LocalDate.class);
                case LINK -> readLinkKey(resultSet, index);
                default -> DataTableRowServiceImpl.readValue(resultSet, alias);
            };

            keys.put(groupColumn.column(), key);
        }

        Map<String, @Nullable Object> values = new LinkedHashMap<>();
        List<Measure> measures = summary.measures();

        for (int index = 0; index < measures.size(); index++) {
            Measure measure = measures.get(index);
            String alias = "m" + index;

            values.put(
                measure.name(),
                measure.function() == DataTableRowSummary.Function.AVERAGE
                    ? readAverage(resultSet, alias) : DataTableRowServiceImpl.readValue(resultSet, alias));
        }

        return new Group(Collections.unmodifiableMap(keys), Collections.unmodifiableMap(values));
    }

    DataTableRowGroups toDataTableRowGroups(List<Group> fetchedGroups) {
        int limit = summary.limit();
        boolean truncated = fetchedGroups.size() > limit;
        List<Group> groups = truncated ? dropCutValue(fetchedGroups, limit) : new ArrayList<>(fetchedGroups);

        if (isLatestFirst()) {
            Collections.reverse(groups);
        }

        return new DataTableRowGroups(groups, truncated);
    }

    String toSql(String tableIdentifier, String whereClause) {
        String keys = IntStream.range(0, groupColumnSpecs.size())
            .mapToObj(index -> "k" + index)
            .collect(Collectors.joining(", "));

        StringBuilder sql = new StringBuilder("SELECT ");

        if (!keys.isEmpty()) {
            sql.append(keys)
                .append(", ");
        }

        sql.append(String.join(", ", measureColumns))
            .append(" FROM (SELECT ")
            .append(String.join(", ", innerColumns))
            .append(" FROM ")
            .append(tableIdentifier)
            .append(whereClause)
            .append(") AS summary_rows");

        if (!keys.isEmpty()) {
            sql.append(" GROUP BY ")
                .append(keys);
        }

        if (!linkLabels.isEmpty()) {
            sql = joinLinkedTables(sql.toString());
        }

        List<String> orderTerms = getOrderTerms();

        if (!orderTerms.isEmpty()) {
            sql.append(" ORDER BY ")
                .append(String.join(", ", orderTerms));
        }

        sql.append(" LIMIT ?");

        return sql.toString();
    }

    List<String> zoneParameters() {
        return List.copyOf(zoneParameters);
    }

    private void addGroupColumn(
        List<ColumnSpec> columnSpecs, GroupColumn groupColumn, UnaryOperator<String> identifierEscaper,
        Function<LinkSpec, LinkedTable> linkedTableFunction) {

        ColumnSpec columnSpec = DataTableRowServiceImpl.getColumnSpec(columnSpecs, groupColumn.column());
        Unit unit = groupColumn.unit();

        if (columnSpec.type() == ColumnType.FILE) {
            throw new DataTableColumnException(
                columnSpec.name(), "Column '%s' holds files and cannot be grouped".formatted(columnSpec.name()));
        }

        if (unit != null) {
            checkType(columnSpec, "The unit " + unit, DATE_TYPES);
        }

        LinkSpec linkSpec = columnSpec.link();
        String labelColumn = groupColumn.labelColumn();

        if (linkSpec != null) {
            if (labelColumn == null) {
                throw new DataTableColumnException(
                    columnSpec.name(),
                    "A group by the link column '%s' needs a label column".formatted(columnSpec.name()));
            }

            LinkedTable linkedTable = linkedTableFunction.apply(linkSpec);

            ColumnSpec labelColumnSpec = DataTableRowServiceImpl.getColumnSpec(linkedTable.columnSpecs(), labelColumn);

            checkType(labelColumnSpec, "A label", LABEL_TYPES);

            linkAliases.add("k" + groupColumnSpecs.size());
            linkLabels.put(
                groupColumnSpecs.size(),
                new LinkLabel(linkedTable.identifier(), identifierEscaper.apply(labelColumnSpec.name())));
        } else if (labelColumn != null) {
            checkType(columnSpec, "A label column", LINK_TYPES);
        }

        String identifier = identifierEscaper.apply(columnSpec.name());

        String key = switch (columnSpec.type()) {
            case STRING -> "NULLIF(" + identifier + ", '')";
            case DATE -> truncate("CAST(" + identifier + " AS TIMESTAMP)", unit);
            case DATE_TIME -> {
                zoneParameters.add(toZoneParameter(summary.timeZone()));

                yield truncate(toLocalTime(identifier), unit);
            }
            default -> identifier;
        };

        innerColumns.add(key + " AS k" + groupColumnSpecs.size());
        groupColumnSpecs.add(columnSpec);
    }

    private void addMeasure(
        List<ColumnSpec> columnSpecs, Measure measure, UnaryOperator<String> identifierEscaper) {

        int index = measureColumns.size();
        String columnName = measure.column();

        if (columnName == null) {
            measureColumns.add("COUNT(*) AS m" + index);

            return;
        }

        ColumnSpec columnSpec = DataTableRowServiceImpl.getColumnSpec(columnSpecs, columnName);
        DataTableRowSummary.Function function = measure.function();

        checkType(
            columnSpec, "The function " + function,
            function == DataTableRowSummary.Function.SUM || function == DataTableRowSummary.Function.AVERAGE
                ? NUMBER_TYPES : ORDERED_TYPES);

        String alias = "c" + index;

        String aggregate = switch (function) {
            case AVERAGE -> "ROUND(AVG(CAST(" + alias + " AS DECIMAL(38, 9))), 9)";
            case COUNT -> "COUNT(*)";
            case MAXIMUM -> "MAX(" + alias + ")";
            case MINIMUM -> "MIN(" + alias + ")";
            case SUM -> "COALESCE(SUM(" + alias + "), 0)";
        };

        innerColumns.add(identifierEscaper.apply(columnSpec.name()) + " AS " + alias);
        measureColumns.add(aggregate + " AS m" + index);
    }

    private static void checkType(ColumnSpec columnSpec, String subject, Set<ColumnType> columnTypes) {
        if (!columnTypes.contains(columnSpec.type())) {
            throw new DataTableColumnException(
                columnSpec.name(),
                "%s does not fit column '%s' of type %s; it fits columns of type %s".formatted(
                    subject, columnSpec.name(), columnSpec.type(),
                    columnTypes.stream()
                        .map(ColumnType::name)
                        .collect(Collectors.joining(", "))));
        }
    }

    private List<Group> dropCutValue(List<Group> fetchedGroups, int limit) {
        List<Group> groups = new ArrayList<>(fetchedGroups.subList(0, limit));

        if (groupColumnSpecs.size() < 2 || !isFirstGroupColumnSortedFirst()) {
            return groups;
        }

        Object cutKey = getFirstKey(fetchedGroups.get(limit));

        List<Group> completeGroups = groups.stream()
            .filter(group -> !Objects.equals(getFirstKey(group), cutKey))
            .collect(Collectors.toCollection(ArrayList::new));

        return completeGroups.isEmpty() ? groups : completeGroups;
    }

    private String getAlias(String name) {
        String lowerCaseName = name.toLowerCase(Locale.ROOT);
        List<GroupColumn> groupColumns = summary.groupColumns();

        for (int index = 0; index < groupColumns.size(); index++) {
            GroupColumn groupColumn = groupColumns.get(index);

            String column = groupColumn.column();

            if (lowerCaseName.equals(column.toLowerCase(Locale.ROOT))) {
                return "k" + index;
            }
        }

        List<Measure> measures = summary.measures();

        for (int index = 0; index < measures.size(); index++) {
            Measure measure = measures.get(index);

            String measureName = measure.name();

            if (lowerCaseName.equals(measureName.toLowerCase(Locale.ROOT))) {
                return "m" + index;
            }
        }

        throw new IllegalArgumentException("Unknown sort: " + name);
    }

    private @Nullable Object getFirstKey(Group group) {
        List<GroupColumn> groupColumns = summary.groupColumns();
        Map<String, @Nullable Object> keys = group.keys();

        GroupColumn firstGroupColumn = groupColumns.getFirst();

        return keys.get(firstGroupColumn.column());
    }

    private List<String> getOrderTerms() {
        List<String> orderTerms = new ArrayList<>();

        for (DataTableRowSort sort : summary.sorts()) {
            String alias = getAlias(sort.column());
            String sortOrder = " " + sort.direction() + " NULLS LAST";

            if (linkAliases.contains(alias)) {
                orderTerms.add(toLabelAlias(alias) + sortOrder);
                orderTerms.add(alias + " NULLS LAST");
            } else {
                orderTerms.add(alias + sortOrder);
            }
        }

        String keyOrder = isLatestFirst() ? " DESC NULLS FIRST" : " NULLS LAST";

        for (int index = 0; index < groupColumnSpecs.size(); index++) {
            String alias = "k" + index;

            if (linkAliases.contains(alias)) {
                orderTerms.add(toLabelAlias(alias) + keyOrder);
            }

            orderTerms.add(alias + keyOrder);
        }

        return orderTerms;
    }

    private boolean isFirstGroupColumnSortedFirst() {
        List<DataTableRowSort> sorts = summary.sorts();

        if (sorts.isEmpty()) {
            return true;
        }

        DataTableRowSort firstSort = sorts.getFirst();

        return "k0".equals(getAlias(firstSort.column()));
    }

    private boolean isLatestFirst() {
        List<DataTableRowSort> sorts = summary.sorts();

        if (groupColumnSpecs.isEmpty() || !sorts.isEmpty()) {
            return false;
        }

        ColumnSpec firstColumnSpec = groupColumnSpecs.getFirst();

        return DATE_TYPES.contains(firstColumnSpec.type());
    }

    private StringBuilder joinLinkedTables(String groupsSql) {
        List<String> columns = new ArrayList<>();
        StringBuilder joins = new StringBuilder();

        for (int index = 0; index < groupColumnSpecs.size(); index++) {
            columns.add("summary_groups.k" + index);
        }

        for (Map.Entry<Integer, LinkLabel> entry : linkLabels.entrySet()) {
            int index = entry.getKey();
            LinkLabel linkLabel = entry.getValue();

            String key = "summary_groups.k" + index;
            String linkedTable = "t" + index;

            columns.add(
                "COALESCE(NULLIF(%s.%s, ''), CAST(%s AS VARCHAR)) AS l%d".formatted(
                    linkedTable, linkLabel.columnIdentifier(), key, index));
            joins.append(
                " LEFT JOIN %s AS %s ON %s.\"id\" = %s".formatted(
                    linkLabel.tableIdentifier(), linkedTable, linkedTable, key));
        }

        for (int index = 0; index < measureColumns.size(); index++) {
            columns.add("summary_groups.m" + index);
        }

        return new StringBuilder("SELECT ")
            .append(String.join(", ", columns))
            .append(" FROM (")
            .append(groupsSql)
            .append(") AS summary_groups")
            .append(joins);
    }

    private static @Nullable BigDecimal readAverage(ResultSet resultSet, String alias) throws SQLException {
        BigDecimal average = resultSet.getBigDecimal(alias);

        return average == null ? null : average.round(AVERAGE_MATH_CONTEXT);
    }

    private static @Nullable LinkKey readLinkKey(ResultSet resultSet, int index) throws SQLException {
        long id = resultSet.getLong("k" + index);

        return resultSet.wasNull() ? null : new LinkKey(id, resultSet.getString("l" + index));
    }

    private static String toLabelAlias(String alias) {
        return "l" + alias.substring(1);
    }

    private String toLocalTime(String identifier) {
        if (!h2) {
            return "((" + identifier + " AT TIME ZONE 'UTC') AT TIME ZONE ?)";
        }

        String utcTime = "CAST(CAST(" + identifier + " AS VARCHAR) || '+00' AS TIMESTAMP WITH TIME ZONE)";
        String zonedText = "CAST(" + utcTime + " AT TIME ZONE ? AS VARCHAR)";

        return "CAST(REGEXP_REPLACE(" + zonedText + ", '[+-][0-9:]+$', '') AS TIMESTAMP)";
    }

    private String toZoneParameter(ZoneId timeZone) {
        if (!h2) {
            return PostgreSqlTimeZones.getName(timeZone);
        }

        ZoneId normalizedTimeZone = timeZone.normalized();

        return ZoneOffset.UTC.equals(normalizedTimeZone) ? "UTC" : normalizedTimeZone.getId();
    }

    private String truncate(String expression, @Nullable Unit unit) {
        String unitName = switch (unit) {
            case null -> "day";
            case DAY -> "day";
            case WEEK -> h2 ? "iso_week" : "week";
            case MONTH -> "month";
            case QUARTER -> "quarter";
            case YEAR -> "year";
        };

        return "CAST(date_trunc('" + unitName + "', " + expression + ") AS DATE)";
    }

    record LinkedTable(String identifier, List<ColumnSpec> columnSpecs) {
    }

    private record LinkLabel(String tableIdentifier, String columnIdentifier) {
    }
}
