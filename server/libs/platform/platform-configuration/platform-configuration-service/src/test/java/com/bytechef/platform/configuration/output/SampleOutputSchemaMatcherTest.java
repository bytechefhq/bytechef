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

package com.bytechef.platform.configuration.output;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.platform.component.domain.ObjectProperty;
import com.bytechef.platform.component.domain.Property;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SampleOutputSchemaMatcherTest {

    @Test
    void testFindMismatchesAcceptsMatchingSample() {
        Property outputSchema = Property.toProperty(
            ComponentDsl.object()
                .properties(
                    ComponentDsl.string("name"), ComponentDsl.integer("age"), ComponentDsl.number("score"),
                    ComponentDsl.bool("active"), ComponentDsl.dateTime("createdAt"),
                    ComponentDsl.array("tags")
                        .items(ComponentDsl.string())));

        List<String> mismatches = SampleOutputSchemaMatcher.findMismatches(
            outputSchema,
            Map.of(
                "name", "Ann", "age", 30, "score", 1.5, "active", true, "createdAt", "2026-12-21T10:00:00Z",
                "tags", List.of("a", "b")));

        assertThat(mismatches).isEmpty();
    }

    @Test
    void testFindMismatchesAcceptsIntegerForNumberAndNullValues() {
        Property outputSchema = Property.toProperty(
            ComponentDsl.object()
                .properties(ComponentDsl.number("score"), ComponentDsl.string("name")
                    .required(true)));

        Map<String, Object> sampleOutput = new HashMap<>();

        sampleOutput.put("score", 3);
        sampleOutput.put("name", null);

        assertThat(SampleOutputSchemaMatcher.findMismatches(outputSchema, sampleOutput)).isEmpty();
    }

    @Test
    void testFindMismatchesReportsNestedPaths() {
        Property outputSchema = Property.toProperty(
            ComponentDsl.object()
                .properties(
                    ComponentDsl.object("body")
                        .properties(
                            ComponentDsl.array("items")
                                .items(
                                    ComponentDsl.object()
                                        .properties(ComponentDsl.number("price"))))));

        List<String> mismatches = SampleOutputSchemaMatcher.findMismatches(
            outputSchema, Map.of("body", Map.of("items", List.of(Map.of("price", "cheap")))));

        assertThat(mismatches).containsExactly("field 'body.items[0].price' must be a number, not a string");
    }

    @Test
    void testFindMismatchesAcceptsAnyFieldOfAnObjectWithoutProperties() {
        Property outputSchema = Property.toProperty(ComponentDsl.object("headers"));

        assertThat(SampleOutputSchemaMatcher.findMismatches(outputSchema, Map.of("x-request-id", "1"))).isEmpty();
    }

    @Test
    void testFindMismatchesChecksAdditionalPropertiesAgainstTheirType() {
        Property outputSchema = Property.toProperty(
            ComponentDsl.object()
                .properties(ComponentDsl.string("id"))
                .additionalProperties(ComponentDsl.integer()));

        assertThat(outputSchema).isInstanceOf(ObjectProperty.class);

        List<String> mismatches = SampleOutputSchemaMatcher.findMismatches(
            outputSchema, Map.of("id", "a", "count", 2, "label", "x"));

        assertThat(mismatches).containsExactly("field 'label' must be an integer, not a string");
    }

    @Test
    void testFindMismatchesReportsWrongContainerTypes() {
        Property outputSchema = Property.toProperty(
            ComponentDsl.object()
                .properties(ComponentDsl.array("rows"), ComponentDsl.object("meta")));

        List<String> mismatches = SampleOutputSchemaMatcher.findMismatches(
            outputSchema, Map.of("rows", "none", "meta", List.of()));

        assertThat(mismatches).containsExactlyInAnyOrder(
            "field 'rows' must be an array, not a string", "field 'meta' must be an object, not an array");
    }

    @Test
    void testFindMismatchesStopsAfterTenMismatches() {
        Property outputSchema = Property.toProperty(ComponentDsl.object()
            .properties(ComponentDsl.string("id")));

        Map<String, Object> sampleOutput = new HashMap<>();

        for (int index = 0; index < 20; index++) {
            sampleOutput.put("field" + index, index);
        }

        assertThat(SampleOutputSchemaMatcher.findMismatches(outputSchema, sampleOutput)).hasSize(10);
    }

    @Test
    void testFindMismatchesReportsWrongRootType() {
        Property outputSchema = Property.toProperty(ComponentDsl.array("rows"));

        assertThat(SampleOutputSchemaMatcher.findMismatches(outputSchema, Map.of("id", 1)))
            .containsExactly("the output must be an array, not an object");
    }
}
