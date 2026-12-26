/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.dto.AppTableQueryDTO;
import com.bytechef.ee.automation.app.dto.AppTableSummaryQueryDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.Place;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.PreviewError;
import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO.State;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Function;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.GroupColumn;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Measure;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary.Unit;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppCallRequestReader {

    private static final int DEFAULT_LIMIT = 50;
    private static final int DEFAULT_SUMMARY_LIMIT = 100;
    private static final int MAX_CONDITION_GROUPS = 20;
    private static final int MAX_FILTER_VALUES = 500;
    private static final int MAX_FILTERS = 100;
    private static final int MAX_GROUP_COLUMNS = 2;
    private static final int MAX_MEASURES = 5;
    private static final int MAX_PREVIEW_REPORT_BYTES = 65_536;
    private static final int MAX_SORTS = 10;
    private static final int MAX_SUMMARY_SORTS = 7;
    private static final TypeReference<Map<String, Object>> MAP_TYPE_REFERENCE = new TypeReference<>() {};
    private static final Pattern ROW_ID_PATTERN = Pattern.compile("-?[0-9]{1,19}");

    private final ApplicationProperties applicationProperties;
    private final ObjectMapper objectMapper;
    private final ObjectReader objectReader;

    ByteChefAppCallRequestReader(ApplicationProperties applicationProperties, ObjectMapper objectMapper) {
        this.applicationProperties = applicationProperties;
        this.objectMapper = objectMapper;
        this.objectReader = objectMapper.reader()
            .with(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .without(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    ByteChefAppCallRequest read(InputStream inputStream) {
        ApplicationProperties.App app = applicationProperties.getApp();

        ApplicationProperties.App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        JsonNode bodyJsonNode = readBody(
            inputStream, Math.clamp(bytechefHosting.getMaxRequestBytes(), 0, Integer.MAX_VALUE - 1));

        String method = readText(bodyJsonNode, "method");

        return switch (method) {
            case "delete" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "rowId"));

                yield new ByteChefAppCallRequest.DeleteRow(readText(bodyJsonNode, "key"), readRowId(bodyJsonNode));
            }
            case "getRun" -> {
                requireFields(bodyJsonNode, Set.of("method", "runId"));

                yield new ByteChefAppCallRequest.GetRun(readText(bodyJsonNode, "runId"));
            }
            case "insert" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "values"));

                yield new ByteChefAppCallRequest.InsertRow(
                    readText(bodyJsonNode, "key"), readMap(bodyJsonNode, "values"));
            }
            case "list" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "query"));

                yield new ByteChefAppCallRequest.ListRows(readText(bodyJsonNode, "key"), readQuery(bodyJsonNode));
            }
            case "options" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "column", "search", "limit", "offset"));

                yield new ByteChefAppCallRequest.ListOptions(
                    readText(bodyJsonNode, "key"), readText(bodyJsonNode, "column"),
                    readOptionalText(bodyJsonNode, "search"), readInt(bodyJsonNode, "limit", DEFAULT_LIMIT),
                    readInt(bodyJsonNode, "offset", 0));
            }
            case "runWorkflow" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "input"));

                yield new ByteChefAppCallRequest.RunWorkflow(
                    readText(bodyJsonNode, "key"),
                    bodyJsonNode.has("input") ? readMap(bodyJsonNode, "input") : Map.of());
            }
            case "summarize" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "query"));

                yield new ByteChefAppCallRequest.SummarizeRows(
                    readText(bodyJsonNode, "key"), readSummaryQuery(bodyJsonNode));
            }
            case "update" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "rowId", "values"));

                yield new ByteChefAppCallRequest.UpdateRow(
                    readText(bodyJsonNode, "key"), readRowId(bodyJsonNode), readMap(bodyJsonNode, "values"));
            }
            default -> throw invalid("The method is unknown");
        };
    }

    ByteChefAppPreviewReportDTO readPreviewReport(InputStream inputStream) {
        JsonNode bodyJsonNode = readBody(inputStream, MAX_PREVIEW_REPORT_BYTES);

        requireFields(bodyJsonNode, Set.of("sha256", "state", "errors"));

        JsonNode errorsJsonNode = bodyJsonNode.get("errors");

        if (errorsJsonNode == null) {
            throw invalid("'errors' must be an array");
        }

        List<PreviewError> errors = new ArrayList<>();

        for (JsonNode errorJsonNode : readElements(errorsJsonNode, "errors")) {
            errors.add(readPreviewError(errorJsonNode));
        }

        return new ByteChefAppPreviewReportDTO(
            readText(bodyJsonNode, "sha256"), readEnum(bodyJsonNode, "state", State.class), errors);
    }

    private static ConfigurationException invalid(String message) {
        return new ConfigurationException(message, AppErrorType.APP_CALL_INVALID);
    }

    private JsonNode readBody(InputStream inputStream, int maxRequestBytes) {
        byte[] bodyBytes;

        try {
            bodyBytes = inputStream.readNBytes(maxRequestBytes + 1);
        } catch (IOException exception) {
            throw invalid("The body could not be read");
        }

        if (bodyBytes.length > maxRequestBytes) {
            throw new ConfigurationException(
                "The body exceeds %d bytes".formatted(maxRequestBytes), AppErrorType.APP_CALL_TOO_LARGE);
        }

        JsonNode bodyJsonNode;

        try {
            bodyJsonNode = objectReader.readTree(bodyBytes);
        } catch (JacksonException exception) {
            throw invalid("The body is not valid JSON");
        }

        if (bodyJsonNode == null || !bodyJsonNode.isObject()) {
            throw invalid("The body must be a JSON object");
        }

        return bodyJsonNode;
    }

    private DataTableRowFilter readCondition(JsonNode conditionJsonNode) {
        requireObject(conditionJsonNode, "condition");
        requireFields(conditionJsonNode, Set.of("column", "operation", "value"));

        String column = readText(conditionJsonNode, "column");
        DataTableRowFilter.Operation operation = readEnum(
            conditionJsonNode, "operation", DataTableRowFilter.Operation.class);
        JsonNode valueJsonNode = conditionJsonNode.get("value");

        if (valueJsonNode != null && valueJsonNode.size() > MAX_FILTER_VALUES) {
            throw invalid("A condition must have at most %d values".formatted(MAX_FILTER_VALUES));
        }

        try {
            return new DataTableRowFilter(
                column, operation,
                valueJsonNode == null ? null : objectMapper.convertValue(valueJsonNode, Object.class));
        } catch (IllegalArgumentException exception) {
            throw invalid("A condition has a value that its operation does not take");
        }
    }

    private List<List<DataTableRowFilter>> readConditions(JsonNode queryJsonNode) {
        List<List<DataTableRowFilter>> conditions = new ArrayList<>();
        int filterCount = 0;

        Collection<JsonNode> groupJsonNodes = readElements(queryJsonNode.get("conditions"), "conditions");

        if (groupJsonNodes.size() > MAX_CONDITION_GROUPS) {
            throw invalid("'conditions' must have at most %d groups".formatted(MAX_CONDITION_GROUPS));
        }

        for (JsonNode groupJsonNode : groupJsonNodes) {
            List<DataTableRowFilter> group = new ArrayList<>();

            Collection<JsonNode> conditionJsonNodes = readElements(groupJsonNode, "conditions");

            filterCount += conditionJsonNodes.size();

            if (filterCount > MAX_FILTERS) {
                throw invalid("'conditions' must have at most %d filters".formatted(MAX_FILTERS));
            }

            for (JsonNode conditionJsonNode : conditionJsonNodes) {
                group.add(readCondition(conditionJsonNode));
            }

            conditions.add(group);
        }

        return conditions;
    }

    private static Collection<JsonNode> readElements(@Nullable JsonNode jsonNode, String name) {
        if (jsonNode == null) {
            return List.of();
        }

        if (!jsonNode.isArray()) {
            throw invalid("'%s' must be an array".formatted(name));
        }

        return jsonNode.values();
    }

    private static <E extends Enum<E>> E readEnum(JsonNode jsonNode, String name, Class<E> enumClass) {
        String text = readText(jsonNode, name);

        for (E enumConstant : enumClass.getEnumConstants()) {
            String enumName = enumConstant.name();

            if (enumName.equals(text)) {
                return enumConstant;
            }
        }

        throw invalid("'%s' has an unknown value".formatted(name));
    }

    private static List<GroupColumn> readGroupColumns(JsonNode queryJsonNode) {
        List<GroupColumn> groupColumns = new ArrayList<>();

        Collection<JsonNode> groupColumnJsonNodes = readElements(queryJsonNode.get("groupBy"), "groupBy");

        if (groupColumnJsonNodes.size() > MAX_GROUP_COLUMNS) {
            throw invalid("'groupBy' must have at most %d entries".formatted(MAX_GROUP_COLUMNS));
        }

        for (JsonNode groupColumnJsonNode : groupColumnJsonNodes) {
            requireObject(groupColumnJsonNode, "group");
            requireFields(groupColumnJsonNode, Set.of("column", "unit"));

            groupColumns.add(
                new GroupColumn(
                    readText(groupColumnJsonNode, "column"),
                    groupColumnJsonNode.hasNonNull("unit") ? readEnum(groupColumnJsonNode, "unit", Unit.class) : null));
        }

        return groupColumns;
    }

    private static int readInt(JsonNode jsonNode, String name, int defaultValue) {
        JsonNode valueJsonNode = jsonNode.get(name);

        if (valueJsonNode == null) {
            return defaultValue;
        }

        if (!valueJsonNode.isIntegralNumber() || !valueJsonNode.canConvertToInt()) {
            throw invalid("'%s' must be a whole number".formatted(name));
        }

        return valueJsonNode.intValue();
    }

    private Map<String, Object> readMap(JsonNode jsonNode, String name) {
        JsonNode valueJsonNode = jsonNode.get(name);

        requireObject(valueJsonNode, name);

        return objectMapper.convertValue(valueJsonNode, MAP_TYPE_REFERENCE);
    }

    private static Measure readMeasure(JsonNode measureJsonNode) {
        requireObject(measureJsonNode, "measure");
        requireFields(measureJsonNode, Set.of("name", "function", "column"));

        String name = readText(measureJsonNode, "name");
        Function function = readEnum(measureJsonNode, "function", Function.class);
        String column = readOptionalText(measureJsonNode, "column");

        try {
            return new Measure(name, function, column);
        } catch (IllegalArgumentException exception) {
            throw invalid(
                "A measure needs a name of at most 100 characters, and a column unless its function is COUNT");
        }
    }

    private static List<Measure> readMeasures(JsonNode queryJsonNode) {
        List<Measure> measures = new ArrayList<>();

        Collection<JsonNode> measureJsonNodes = readElements(queryJsonNode.get("measures"), "measures");

        if (measureJsonNodes.isEmpty() || measureJsonNodes.size() > MAX_MEASURES) {
            throw invalid("'measures' must have 1 to %d entries".formatted(MAX_MEASURES));
        }

        for (JsonNode measureJsonNode : measureJsonNodes) {
            measures.add(readMeasure(measureJsonNode));
        }

        return measures;
    }

    private static @Nullable String readOptionalText(JsonNode jsonNode, String name) {
        JsonNode valueJsonNode = jsonNode.get(name);

        if (valueJsonNode == null || valueJsonNode.isNull()) {
            return null;
        }

        if (!valueJsonNode.isString()) {
            throw invalid("'%s' must be text".formatted(name));
        }

        return valueJsonNode.stringValue();
    }

    private static @Nullable Integer readPosition(JsonNode jsonNode, String name) {
        JsonNode valueJsonNode = jsonNode.get(name);

        if (valueJsonNode == null || valueJsonNode.isNull()) {
            return null;
        }

        if (!valueJsonNode.isIntegralNumber()) {
            throw invalid("'%s' must be a whole number".formatted(name));
        }

        return valueJsonNode.canConvertToInt() ? valueJsonNode.intValue() : null;
    }

    private static PreviewError readPreviewError(JsonNode errorJsonNode) {
        requireObject(errorJsonNode, "error");
        requireFields(errorJsonNode, Set.of("place", "code", "line", "column", "detail"));

        return new PreviewError(
            readEnum(errorJsonNode, "place", Place.class), readOptionalText(errorJsonNode, "code"),
            readPosition(errorJsonNode, "line"), readPosition(errorJsonNode, "column"),
            readOptionalText(errorJsonNode, "detail"));
    }

    private AppTableQueryDTO readQuery(JsonNode bodyJsonNode) {
        JsonNode queryJsonNode = bodyJsonNode.get("query");

        if (queryJsonNode == null) {
            return new AppTableQueryDTO(List.of(), List.of(), DEFAULT_LIMIT, 0);
        }

        requireObject(queryJsonNode, "query");
        requireFields(queryJsonNode, Set.of("conditions", "limit", "offset", "sorts"));

        return new AppTableQueryDTO(
            readConditions(queryJsonNode), readSorts(queryJsonNode, MAX_SORTS),
            readInt(queryJsonNode, "limit", DEFAULT_LIMIT), readInt(queryJsonNode, "offset", 0));
    }

    private static long readRowId(JsonNode bodyJsonNode) {
        JsonNode rowIdJsonNode = bodyJsonNode.get("rowId");

        if (rowIdJsonNode != null && rowIdJsonNode.isIntegralNumber() && rowIdJsonNode.canConvertToLong()) {
            return rowIdJsonNode.longValue();
        }

        if (rowIdJsonNode != null && rowIdJsonNode.isString()) {
            String rowId = rowIdJsonNode.stringValue();

            Matcher rowIdMatcher = ROW_ID_PATTERN.matcher(rowId);

            if (rowIdMatcher.matches()) {
                try {
                    return Long.parseLong(rowId);
                } catch (NumberFormatException exception) {
                    throw invalid("'rowId' must be a row id");
                }
            }
        }

        throw invalid("'rowId' must be a row id");
    }

    private static List<DataTableRowSort> readSorts(JsonNode queryJsonNode, int maxSorts) {
        List<DataTableRowSort> sorts = new ArrayList<>();

        Collection<JsonNode> sortJsonNodes = readElements(queryJsonNode.get("sorts"), "sorts");

        if (sortJsonNodes.size() > maxSorts) {
            throw invalid("'sorts' must have at most %d entries".formatted(maxSorts));
        }

        for (JsonNode sortJsonNode : sortJsonNodes) {
            requireObject(sortJsonNode, "sort");
            requireFields(sortJsonNode, Set.of("column", "direction"));

            sorts.add(
                new DataTableRowSort(
                    readText(sortJsonNode, "column"),
                    readEnum(sortJsonNode, "direction", DataTableRowSort.Direction.class)));
        }

        return sorts;
    }

    private AppTableSummaryQueryDTO readSummaryQuery(JsonNode bodyJsonNode) {
        JsonNode queryJsonNode = bodyJsonNode.get("query");

        requireObject(queryJsonNode, "query");
        requireFields(
            queryJsonNode, Set.of("conditions", "groupBy", "limit", "measures", "sorts", "timeZone"));

        return new AppTableSummaryQueryDTO(
            readConditions(queryJsonNode), readGroupColumns(queryJsonNode), readMeasures(queryJsonNode),
            readSorts(queryJsonNode, MAX_SUMMARY_SORTS), readInt(queryJsonNode, "limit", DEFAULT_SUMMARY_LIMIT),
            readOptionalText(queryJsonNode, "timeZone"));
    }

    private static String readText(JsonNode jsonNode, String name) {
        JsonNode valueJsonNode = jsonNode.get(name);

        if (valueJsonNode == null || !valueJsonNode.isString()) {
            throw invalid("'%s' must be text".formatted(name));
        }

        String text = valueJsonNode.stringValue();

        if (text.isBlank() || text.indexOf('\0') >= 0) {
            throw invalid("'%s' must be text".formatted(name));
        }

        return text;
    }

    private static void requireFields(JsonNode jsonNode, Set<String> names) {
        if (!names.containsAll(jsonNode.propertyNames())) {
            throw invalid("The body has a field that does not belong there");
        }
    }

    private static void requireObject(@Nullable JsonNode jsonNode, String name) {
        if (jsonNode == null || !jsonNode.isObject()) {
            throw invalid("'%s' must be an object".formatted(name));
        }
    }
}
