/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.ee.automation.app.dto.ByteChefAppTableQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.execution.domain.DataTableRowFilter;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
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
    private static final TypeReference<Map<String, Object>> MAP_TYPE_REFERENCE = new TypeReference<>() {};
    private static final Pattern ROW_ID_PATTERN = Pattern.compile("-?[0-9]{1,19}");

    private final ObjectMapper objectMapper;
    private final ObjectReader objectReader;

    ByteChefAppCallRequestReader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.objectReader = objectMapper.reader()
            .with(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .without(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    ByteChefAppCallRequest read(InputStream inputStream) {
        JsonNode bodyJsonNode;

        try {
            bodyJsonNode = objectReader.readTree(inputStream);
        } catch (JacksonException exception) {
            throw invalid("The body is not valid JSON");
        }

        if (bodyJsonNode == null || !bodyJsonNode.isObject()) {
            throw invalid("The body must be a JSON object");
        }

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
            case "runWorkflow" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "input"));

                yield new ByteChefAppCallRequest.RunWorkflow(
                    readText(bodyJsonNode, "key"),
                    bodyJsonNode.has("input") ? readMap(bodyJsonNode, "input") : Map.of());
            }
            case "update" -> {
                requireFields(bodyJsonNode, Set.of("method", "key", "rowId", "values"));

                yield new ByteChefAppCallRequest.UpdateRow(
                    readText(bodyJsonNode, "key"), readRowId(bodyJsonNode), readMap(bodyJsonNode, "values"));
            }
            default -> throw invalid("The method is unknown");
        };
    }

    private static ConfigurationException invalid(String message) {
        return new ConfigurationException(message, AppErrorType.APP_CALL_INVALID);
    }

    private DataTableRowFilter readCondition(JsonNode conditionJsonNode) {
        requireObject(conditionJsonNode, "condition");
        requireFields(conditionJsonNode, Set.of("column", "operation", "value"));

        String column = readText(conditionJsonNode, "column");
        DataTableRowFilter.Operation operation = readEnum(
            conditionJsonNode, "operation", DataTableRowFilter.Operation.class);
        JsonNode valueJsonNode = conditionJsonNode.get("value");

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

        for (JsonNode groupJsonNode : readElements(queryJsonNode.get("conditions"), "conditions")) {
            List<DataTableRowFilter> group = new ArrayList<>();

            for (JsonNode conditionJsonNode : readElements(groupJsonNode, "conditions")) {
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

    private ByteChefAppTableQueryDTO readQuery(JsonNode bodyJsonNode) {
        JsonNode queryJsonNode = bodyJsonNode.get("query");

        if (queryJsonNode == null) {
            return new ByteChefAppTableQueryDTO(List.of(), List.of(), DEFAULT_LIMIT, 0);
        }

        requireObject(queryJsonNode, "query");
        requireFields(queryJsonNode, Set.of("conditions", "limit", "offset", "sorts"));

        return new ByteChefAppTableQueryDTO(
            readConditions(queryJsonNode), readSorts(queryJsonNode), readInt(queryJsonNode, "limit", DEFAULT_LIMIT),
            readInt(queryJsonNode, "offset", 0));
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

    private static List<DataTableRowSort> readSorts(JsonNode queryJsonNode) {
        List<DataTableRowSort> sorts = new ArrayList<>();

        for (JsonNode sortJsonNode : readElements(queryJsonNode.get("sorts"), "sorts")) {
            requireObject(sortJsonNode, "sort");
            requireFields(sortJsonNode, Set.of("column", "direction"));

            sorts.add(
                new DataTableRowSort(
                    readText(sortJsonNode, "column"),
                    readEnum(sortJsonNode, "direction", DataTableRowSort.Direction.class)));
        }

        return sorts;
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
