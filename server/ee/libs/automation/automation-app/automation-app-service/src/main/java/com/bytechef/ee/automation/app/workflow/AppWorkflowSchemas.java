/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.workflow;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.constant.JobInputConstants;
import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads and applies the JSON Schema a Call-workflow trigger declares for its input. A blank schema declares nothing and
 * accepts any input; a schema that cannot be read is reported with {@link IllegalArgumentException}.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppWorkflowSchemas {

    public static final String CALLER_PROPERTY = JobInputConstants.CALLER_INPUT;

    private static final String SUPPORTED_DIALECT = "https://json-schema.org/draft/2020-12/schema";
    private static final Set<String> PRIMITIVE_TYPES = Set.of("boolean", "integer", "null", "number", "string");
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
        .build();
    private static final SchemaRegistry SCHEMA_REGISTRY = SchemaRegistry.withDefaultDialect(
        SpecificationVersion.DRAFT_2020_12);

    private AppWorkflowSchemas() {
    }

    @SuppressWarnings("unchecked")
    public static @Nullable Map<String, Object> parse(@Nullable String jsonSchema) {
        if (jsonSchema == null || jsonSchema.isBlank()) {
            return null;
        }

        try {
            return JSON_MAPPER.readValue(jsonSchema, Map.class);
        } catch (JacksonException jacksonException) {
            throw new IllegalArgumentException("The schema is not valid JSON", jacksonException);
        }
    }

    /**
     * Checks that a schema can be both parsed and compiled, references included. A blank schema is readable.
     *
     * @throws IllegalArgumentException when the schema is not valid JSON or not a compilable JSON Schema
     */
    public static void checkReadable(@Nullable String jsonSchema) {
        if (jsonSchema == null || jsonSchema.isBlank()) {
            return;
        }

        compile(jsonSchema);
    }

    public static List<String> validate(@Nullable String inputSchema, Map<String, ?> input) {
        if (inputSchema == null || inputSchema.isBlank()) {
            return List.of();
        }

        Schema schema = compile(inputSchema);

        JsonNode inputNode = JSON_MAPPER.valueToTree(input);

        try {
            return schema.validate(inputNode)
                .stream()
                .map(Error::getMessage)
                .toList();
        } catch (RuntimeException runtimeException) {
            throw new IllegalArgumentException("The input schema cannot be applied", runtimeException);
        }
    }

    public static void checkClosedObjectSchema(@Nullable Map<String, Object> schema) {
        if (schema == null || !typesOf(schema).contains("object")) {
            throw notClosed("");
        }

        checkClosed(schema, "");

        if (schema.get("properties") instanceof Map<?, ?> properties && properties.containsKey(CALLER_PROPERTY)) {
            throw new ConfigurationException(
                "The input schema declares '%s', which ByteChef sets itself".formatted(CALLER_PROPERTY),
                AppErrorType.WORKFLOW_SCHEMA_DECLARES_CALLER);
        }
    }

    private static void checkClosed(Object node, String pointer) {
        if (Boolean.FALSE.equals(node)) {
            return;
        }

        if (!(node instanceof Map<?, ?> schema)) {
            throw notClosed(pointer);
        }

        if (schema.containsKey("$schema") && !SUPPORTED_DIALECT.equals(schema.get("$schema"))) {
            throw notClosed(pointer);
        }

        if (schema.containsKey("$ref") || schema.containsKey("patternProperties")) {
            throw notClosed(pointer);
        }

        if (!schema.containsKey("enum") && !schema.containsKey("const")) {
            checkClosedByType(schema, pointer);
        }

        checkClosedBranches(schema, pointer);
    }

    private static void checkClosedByType(Map<?, ?> schema, String pointer) {
        Set<String> types = typesOf(schema);

        if (types.isEmpty()) {
            throw notClosed(pointer);
        }

        for (String type : types) {
            if (!"object".equals(type) && !"array".equals(type) && !PRIMITIVE_TYPES.contains(type)) {
                throw notClosed(pointer);
            }
        }

        if (types.contains("object")) {
            if (!Boolean.FALSE.equals(schema.get("additionalProperties"))) {
                throw notClosed(pointer);
            }

            if (schema.get("properties") instanceof Map<?, ?> properties) {
                for (Map.Entry<?, ?> property : properties.entrySet()) {
                    checkClosed(property.getValue(),
                        pointer + "/properties/" + escape(String.valueOf(property.getKey())));
                }
            } else if (schema.containsKey("properties")) {
                throw notClosed(pointer + "/properties");
            }
        }

        if (types.contains("array")) {
            if (!schema.containsKey("items")) {
                throw notClosed(pointer);
            }

            checkClosed(schema.get("items"), pointer + "/items");

            if (schema.containsKey("prefixItems")) {
                checkClosedList(schema.get("prefixItems"), pointer + "/prefixItems");
            }
        }
    }

    private static void checkClosedBranches(Map<?, ?> schema, String pointer) {
        for (String keyword : List.of("allOf", "anyOf", "oneOf")) {
            if (schema.containsKey(keyword)) {
                checkClosedList(schema.get(keyword), pointer + "/" + keyword);
            }
        }

        for (String keyword : List.of("not", "if", "then", "else")) {
            if (schema.containsKey(keyword)) {
                checkClosed(schema.get(keyword), pointer + "/" + keyword);
            }
        }
    }

    private static void checkClosedList(Object nodes, String pointer) {
        if (!(nodes instanceof List<?> list)) {
            throw notClosed(pointer);
        }

        for (int i = 0; i < list.size(); i++) {
            checkClosed(list.get(i), pointer + "/" + i);
        }
    }

    private static String escape(String token) {
        String escaped = token.replace("~", "~0");

        return escaped.replace("/", "~1");
    }

    private static ConfigurationException notClosed(String pointer) {
        return new ConfigurationException(
            "The input schema accepts undeclared properties at '#%s'".formatted(pointer),
            AppErrorType.WORKFLOW_SCHEMA_NOT_CLOSED);
    }

    private static Set<String> typesOf(Map<?, ?> schema) {
        Object type = schema.get("type");

        if (type instanceof String name) {
            return Set.of(name);
        }

        if (type instanceof List<?> names) {
            return names.stream()
                .map(String::valueOf)
                .collect(Collectors.toSet());
        }

        return Set.of();
    }

    private static Schema compile(String jsonSchema) {
        try {
            Schema schema = SCHEMA_REGISTRY.getSchema(JSON_MAPPER.readTree(jsonSchema));

            schema.initializeValidators();

            return schema;
        } catch (JacksonException jacksonException) {
            throw new IllegalArgumentException("The schema is not valid JSON", jacksonException);
        } catch (RuntimeException runtimeException) {
            throw new IllegalArgumentException("The schema is not a compilable JSON Schema", runtimeException);
        }
    }
}
