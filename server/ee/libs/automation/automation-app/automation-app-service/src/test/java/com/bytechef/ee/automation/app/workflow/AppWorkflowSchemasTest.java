/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @version ee
 */
class AppWorkflowSchemasTest {

    private static final String SCHEMA = """
        {"type": "object",
         "properties": {"orderId": {"type": "string"}, "amount": {"type": "number"}},
         "required": ["orderId"]}
        """;

    @Test
    void testValidInputHasNoErrors() {
        assertThat(AppWorkflowSchemas.validate(SCHEMA, Map.of("orderId", "A-1", "amount", 12.5))).isEmpty();
    }

    @Test
    void testMissingRequiredFieldIsReported() {
        assertThat(AppWorkflowSchemas.validate(SCHEMA, Map.of("amount", 12.5)))
            .singleElement()
            .asString()
            .contains("orderId");
    }

    @Test
    void testWrongTypeIsReported() {
        assertThat(AppWorkflowSchemas.validate(SCHEMA, Map.of("orderId", 7))).isNotEmpty();
    }

    @Test
    void testNoSchemaAcceptsAnyInput() {
        assertThat(AppWorkflowSchemas.validate(null, Map.of("anything", true))).isEmpty();
        assertThat(AppWorkflowSchemas.validate("  ", Map.of("anything", true))).isEmpty();
    }

    @Test
    void testUnparseableSchemaThrows() {
        assertThatThrownBy(() -> AppWorkflowSchemas.validate("{not json", Map.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testParseReturnsTheSchemaAsAMap() {
        assertThat(AppWorkflowSchemas.parse(SCHEMA)).containsEntry("type", "object");
        assertThat(AppWorkflowSchemas.parse(null)).isNull();
    }

    @Test
    void testSchemaWithAnUnresolvableReferenceIsNotReadable() {
        String schema = """
            {"$ref": "#/definitions/missing"}
            """;

        assertThatThrownBy(() -> AppWorkflowSchemas.checkReadable(schema))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AppWorkflowSchemas.validate(schema, Map.of("orderId", "A-1")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testSchemaWithAnInvalidPatternIsNotReadable() {
        String schema = """
            {"pattern": "["}
            """;

        assertThatThrownBy(() -> AppWorkflowSchemas.checkReadable(schema))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AppWorkflowSchemas.validate(schema, Map.of("orderId", "A-1")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testReadableSchemaPassesTheCheck() {
        assertThatCode(() -> AppWorkflowSchemas.checkReadable(SCHEMA)).doesNotThrowAnyException();
        assertThatCode(() -> AppWorkflowSchemas.checkReadable(null)).doesNotThrowAnyException();
        assertThatThrownBy(() -> AppWorkflowSchemas.checkReadable("{not json"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testClosedSchemaIsAccepted() {
        String schema = """
            {"type": "object", "additionalProperties": false,
             "properties": {
               "orderId": {"type": "string"},
               "kind": {"enum": ["a", "b"]},
               "fixed": {"const": 1},
               "tags": {"type": "array", "items": {"type": "string"}},
               "pair": {"type": "array", "prefixItems": [{"type": "string"}, {"type": "integer"}], "items": false},
               "address": {"type": "object", "additionalProperties": false,
                           "properties": {"city": {"type": ["string", "null"]}}},
               "choice": {"type": ["string", "integer"], "anyOf": [{"type": "string"}, {"type": "integer"}]},
               "maybe": {"type": ["object", "null"], "additionalProperties": false}
             }}
            """;

        assertThatCode(() -> AppWorkflowSchemas.checkClosedObjectSchema(AppWorkflowSchemas.parse(schema)))
            .doesNotThrowAnyException();
    }

    @Test
    void testSchemaOfTheCurrentDialectIsAccepted() {
        String schema = """
            {"$schema": "https://json-schema.org/draft/2020-12/schema",
             "type": "object", "additionalProperties": false,
             "properties": {"$schema": {"type": "string"},
                            "x": {"$schema": "https://json-schema.org/draft/2020-12/schema", "const": 1}}}
            """;

        assertThatCode(() -> AppWorkflowSchemas.checkClosedObjectSchema(AppWorkflowSchemas.parse(schema)))
            .doesNotThrowAnyException();
    }

    @Test
    void testMissingSchemaIsNotClosed() {
        assertNotClosed(null, "#");
    }

    @ParameterizedTest
    @MethodSource("openSchemas")
    void testOpenSchemaIsRefusedAtThePointerOfTheFirstOpenPlace(String schema, String pointer) {
        assertNotClosed(AppWorkflowSchemas.parse(schema), pointer);
    }

    @Test
    void testDeclaringTheCallerAtTheRootIsRefused() {
        String schema = """
            {"type": "object", "additionalProperties": false, "properties": {"__caller": {"type": "string"}}}
            """;

        assertThatThrownBy(() -> AppWorkflowSchemas.checkClosedObjectSchema(AppWorkflowSchemas.parse(schema)))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.WORKFLOW_SCHEMA_DECLARES_CALLER.getErrorKey());
    }

    @Test
    void testCallerDeclaredBelowTheRootIsAllowed() {
        String schema = """
            {"type": "object", "additionalProperties": false,
             "properties": {"nested": {"type": "object", "additionalProperties": false,
                                       "properties": {"__caller": {"type": "string"}}}}}
            """;

        assertThatCode(() -> AppWorkflowSchemas.checkClosedObjectSchema(AppWorkflowSchemas.parse(schema)))
            .doesNotThrowAnyException();
    }

    private static void assertNotClosed(Map<String, Object> schema, String pointer) {
        assertThatThrownBy(() -> AppWorkflowSchemas.checkClosedObjectSchema(schema))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'" + pointer + "'")
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.WORKFLOW_SCHEMA_NOT_CLOSED.getErrorKey());
    }

    private static Stream<Arguments> openSchemas() {
        return Stream.of(
            Arguments.of(
                """
                    {"$schema": "http://json-schema.org/draft-04/schema#", "type": "object",
                     "additionalProperties": false, "properties": {"x": {"const": 1}}}
                    """,
                "#"),
            Arguments.of(
                """
                    {"$schema": "http://json-schema.org/draft-04/schema#", "type": "object", "const": {"a": 1}}
                    """,
                "#"),
            Arguments.of(
                """
                    {"$schema": "http://json-schema.org/draft-07/schema#", "type": "object",
                     "additionalProperties": false, "properties": {"x": {"type": "string"}}}
                    """,
                "#"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"x": {"$schema": "http://json-schema.org/draft-04/schema#", "const": 1}}}
                    """,
                "#/properties/x"),
            Arguments.of("{\"type\": \"string\"}", "#"),
            Arguments.of("{\"type\": \"array\", \"items\": {\"type\": \"string\"}}", "#"),
            Arguments.of("{\"type\": \"object\"}", "#"),
            Arguments.of("{\"type\": \"object\", \"additionalProperties\": true}", "#"),
            Arguments.of("{\"type\": \"object\", \"additionalProperties\": {\"type\": \"string\"}}", "#"),
            Arguments.of("{\"additionalProperties\": false}", "#"),
            Arguments.of(
                "{\"type\": \"object\", \"additionalProperties\": false, \"patternProperties\": {\"^a\": {}}}",
                "#"),
            Arguments.of("{\"$ref\": \"#/$defs/x\", \"type\": \"object\", \"additionalProperties\": false}", "#"),
            Arguments.of(
                "{\"type\": [\"object\", \"null\"]}", "#"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"item": {"type": "object"}}}
                    """,
                "#/properties/item"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"item": {"description": "untyped"}}}
                    """,
                "#/properties/item"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"a/b": {"type": "object", "additionalProperties": false,
                                            "properties": {"c": {"type": ["object", "null"]}}}}}
                    """,
                "#/properties/a~1b/properties/c"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"item": {"$ref": "#/$defs/item"}}, "$defs": {"item": {"type": "string"}}}
                    """,
                "#/properties/item"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"list": {"type": "array"}}}
                    """,
                "#/properties/list"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"list": {"type": "array", "items": {"type": "object"}}}}
                    """,
                "#/properties/list/items"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"list": {"type": "array", "items": false, "prefixItems": [{}]}}}
                    """,
                "#/properties/list/prefixItems/0"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"list": {"type": "array", "items": true}}}
                    """,
                "#/properties/list/items"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"x": {"type": "string", "anyOf": [{"type": "string"}, {"type": "object"}]}}}
                    """,
                "#/properties/x/anyOf/1"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "properties": {"x": {"type": "string", "oneOf": [{"type": "string"}, {}]}}}
                    """,
                "#/properties/x/oneOf/1"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "allOf": [{"type": "object"}]}
                    """,
                "#/allOf/0"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false, "not": {}}
                    """,
                "#/not"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "if": {"type": "object"}, "then": {"type": "object", "additionalProperties": false}}
                    """,
                "#/if"),
            Arguments.of(
                """
                    {"type": "object", "additionalProperties": false,
                     "if": {"type": "string"}, "then": {"type": "string"}, "else": {"properties": {}}}
                    """,
                "#/else"));
    }
}
