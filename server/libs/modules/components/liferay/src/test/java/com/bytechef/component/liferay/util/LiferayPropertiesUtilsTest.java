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

package com.bytechef.component.liferay.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.extension.MockContextSetupExtension;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Marija Horvat
 */
@ExtendWith(MockContextSetupExtension.class)
class LiferayPropertiesUtilsTest {

    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);

    @Test
    void testCreatePropertiesForParameters(
        ActionContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp,
        ArgumentCaptor<ContextFunction<Http, Executor>> httpFunctionArgumentCaptor,
        ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor) {

        Map<String, Object> schema = Map.of(
            "type", "object",
            "properties", Map.of(
                "id", Map.of(
                    "type", "integer",
                    "readOnly", false),
                "name", Map.of(
                    "type", "string")));

        Map<String, Object> method = new LinkedHashMap<>();
        method.put("parameters", List.of(
            Map.of(
                "in", "query",
                "name", "filter",
                "schema", Map.of("type", "string"),
                "required", true)));

        method.put("requestBody", Map.of(
            "content", Map.of(
                "application/json", Map.of(
                    "schema", schema))));

        Map<String, Object> paths = new LinkedHashMap<>();
        paths.put("/v1/test", Map.of("get", method));

        Map<String, Object> api = Map.of(
            "info", Map.of("version", "v1"),
            "paths", paths);

        when(mockedHttp.get(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(api);

        PropertiesContainer result = LiferayPropertiesUtils.createPropertiesForParameters("testapp",
            "GET /test", mockedContext);

        List<String> bodyParams = result.bodyParameters();
        List<String> queryParams = result.queryParameters();

        assertTrue(queryParams.contains("filter"));
        assertTrue(bodyParams.contains("id"));
        assertTrue(bodyParams.contains("name"));
        assertNotNull(httpFunctionArgumentCaptor.getValue());

        ConfigurationBuilder configurationBuilder = configurationBuilderArgumentCaptor.getValue();
        Http.Configuration configuration = configurationBuilder.build();

        assertEquals(Http.ResponseType.JSON, configuration.getResponseType());
        assertEquals("/o/testapp/openapi.json", stringArgumentCaptor.getValue());
    }

    @Test
    void testCreatePropertiesForParametersKeepsNestedObjectFields(
        ActionContext mockedContext, Response mockedResponse, Executor mockedExecutor, Http mockedHttp) {

        Map<String, Object> listEntrySchema = Map.of(
            "type", "object",
            "properties", Map.of(
                "key", Map.of("type", "string"),
                "name", Map.of("type", "string"),
                "name_i18n", Map.of(
                    "type", "object", "additionalProperties", Map.of("type", "string"), "readOnly", true)));

        Map<String, Object> commentSchema = Map.of(
            "type", "object",
            "properties", Map.of(
                "text", Map.of("type", "string"),
                "parentComment", Map.of("$ref", "#/components/schemas/Comment")));

        Map<String, Object> placeSchema = Map.of(
            "required", List.of("naziv", "tipMjesta"),
            "type", "object",
            "properties", Map.of(
                "naziv", Map.of("type", "string"),
                "tipMjesta", Map.of("$ref", "#/components/schemas/ListEntry"),
                "comments", Map.of("type", "array", "items", Map.of("$ref", "#/components/schemas/Comment")),
                "taxonomyCategoryIds", Map.of("type", "array", "items", Map.of("type", "integer")),
                "friendlyUrlPath_i18n", Map.of(
                    "type", "object", "additionalProperties", Map.of("type", "string"))));

        Map<String, Object> method = Map.of(
            "parameters", List.of(
                Map.of(
                    "in", "path", "name", "externalReferenceCode", "schema", Map.of("type", "string"), "required",
                    true),
                Map.of("in", "query", "name", "fields", "schema", Map.of("type", "string"), "required", false)),
            "requestBody", Map.of(
                "content", Map.of(
                    "application/json", Map.of(
                        "schema", Map.of("$ref", "#/components/schemas/CounterfeitCirculationPlace")))));

        Map<String, Object> api = Map.of(
            "info", Map.of("version", "v1.0"),
            "paths", Map.of("/by-external-reference-code/{externalReferenceCode}", Map.of("put", method)),
            "components", Map.of(
                "schemas", Map.of(
                    "Comment", commentSchema,
                    "CounterfeitCirculationPlace", placeSchema,
                    "ListEntry", listEntrySchema)));

        when(mockedHttp.get(stringArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedResponse.getBody(any(TypeReference.class)))
            .thenReturn(api);

        PropertiesContainer propertiesContainer = LiferayPropertiesUtils.createPropertiesForParameters(
            "c/counterfeitcirculationplaces", "PUT /by-external-reference-code/{externalReferenceCode}",
            mockedContext);

        assertEquals(
            Set.of("naziv", "tipMjesta", "comments", "taxonomyCategoryIds", "friendlyUrlPath_i18n"),
            Set.copyOf(propertiesContainer.bodyParameters()));

        Map<String, Property.ValueProperty<?>> properties = propertiesContainer.properties()
            .stream()
            .collect(Collectors.toMap(Property.ValueProperty::getName, property -> property));

        Property.ObjectProperty tipMjestaProperty = (Property.ObjectProperty) properties.get("tipMjesta");

        assertEquals(Set.of("key", "name"), getNames(tipMjestaProperty.getProperties()));
        assertTrue(tipMjestaProperty.getRequired());
        assertTrue(properties.get("naziv")
            .getRequired());
        assertFalse(properties.get("taxonomyCategoryIds")
            .getRequired());
        assertTrue(properties.get("externalReferenceCode")
            .getRequired());
        assertFalse(properties.get("fields")
            .getRequired());

        Property.ArrayProperty taxonomyCategoryIdsProperty = (Property.ArrayProperty) properties.get(
            "taxonomyCategoryIds");

        assertInstanceOf(Property.IntegerProperty.class, taxonomyCategoryIdsProperty.getItems()
            .getFirst());

        Property.ArrayProperty commentsProperty = (Property.ArrayProperty) properties.get("comments");

        Property.ObjectProperty commentProperty = (Property.ObjectProperty) commentsProperty.getItems()
            .getFirst();

        assertEquals(Set.of("text", "parentComment"), getNames(commentProperty.getProperties()));

        Property.ObjectProperty parentCommentProperty = (Property.ObjectProperty) commentProperty.getProperties()
            .stream()
            .filter(property -> "parentComment".equals(property.getName()))
            .findFirst()
            .orElseThrow();

        assertTrue(parentCommentProperty.getProperties()
            .isEmpty(), "A schema that refers to itself must not be expanded again");

        Property.ObjectProperty friendlyUrlPathProperty = (Property.ObjectProperty) properties.get(
            "friendlyUrlPath_i18n");

        assertTrue(friendlyUrlPathProperty.getProperties()
            .isEmpty());
    }

    private static Set<String> getNames(List<? extends Property.ValueProperty<?>> properties) {
        return properties.stream()
            .map(Property.ValueProperty::getName)
            .collect(Collectors.toSet());
    }
}
