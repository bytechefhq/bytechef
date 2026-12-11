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

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.Context.Http.responseType;
import static com.bytechef.component.liferay.constant.LiferayConstants.BODY;
import static com.bytechef.component.liferay.constant.LiferayConstants.HEADER;
import static com.bytechef.component.liferay.constant.LiferayConstants.HIDDEN_PROPERTIES;
import static com.bytechef.component.liferay.constant.LiferayConstants.PATH;
import static com.bytechef.component.liferay.constant.LiferayConstants.QUERY;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ComponentDsl.ModifiableArrayProperty;
import com.bytechef.component.definition.ComponentDsl.ModifiableObjectProperty;
import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Context.Http.ResponseType;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TypeReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * @author Marija Horvat
 * @author Nikolina Spehar
 */
public class LiferayPropertiesUtils {

    private LiferayPropertiesUtils() {
    }

    public static PropertiesContainer createPropertiesForParameters(
        String application, String endpoint, ActionContext context) {

        String url = "/o/" + application + "/openapi.json";

        return getPropertiesContainer(url, endpoint, context);
    }

    private static List<Map<String, Object>> extractPropertiesFromSchema(
        Map<?, ?> schema, Map<String, ?> specification) {

        List<Map<String, Object>> result = new ArrayList<>();

        Map<?, ?> resolvedSchema = resolveSchema(schema, specification, new HashSet<>());

        if (!(resolvedSchema.get("properties") instanceof Map<?, ?> schemaProperties)) {
            return result;
        }

        List<?> requiredNames = resolvedSchema.get("required") instanceof List<?> list ? list : List.of();

        for (Map.Entry<?, ?> entry : schemaProperties.entrySet()) {
            String name = String.valueOf(entry.getKey());

            if (!(entry.getValue() instanceof Map<?, ?> propertySchema) || isReadOnly(propertySchema)) {
                continue;
            }

            Map<String, Object> field = new HashMap<>();

            field.put("name", name);
            field.put("schema", propertySchema);
            field.put("in", BODY);
            field.put("required", requiredNames.contains(name));

            result.add(field);
        }

        return result;
    }

    private static ModifiableValueProperty<?, ?> createProperty(
        Map<String, ?> parameterMap, Map<String, ?> specification, List<String> bodyParameters,
        List<String> headerParameters, List<String> pathParameters, List<String> queryParameters) {

        String in = (String) parameterMap.get("in");
        String name = (String) parameterMap.get("name");

        if (in == null || name == null) {
            return null;
        }

        switch (in) {
            case BODY -> bodyParameters.add(name);
            case HEADER -> headerParameters.add(name);
            case PATH -> pathParameters.add(name);
            case QUERY -> queryParameters.add(name);
            default -> throw new IllegalArgumentException("Unknown parameter type: " + in);
        }

        if (!(parameterMap.get("schema") instanceof Map<?, ?> schema)) {
            return null;
        }

        ModifiableValueProperty<?, ?> property = createSchemaProperty(name, schema, specification, new HashSet<>());

        if (property == null) {
            return null;
        }

        return property.required(Boolean.TRUE.equals(parameterMap.get("required")));
    }

    /**
     * Converts an OpenAPI schema to a property, keeping the structure of the schema: an object schema becomes an object
     * property with its own nested properties, so its value is sent as a nested JSON object (for example a picklist
     * field as <code>"tipMjesta": {"key": "value"}</code>).
     *
     * @param name               the property name, or {@code null} for the items of an array
     * @param schema             the schema of the property, possibly a <code>$ref</code>
     * @param specification      the OpenAPI specification the references are resolved against
     * @param resolvedReferences the references resolved on the way to this schema; a schema that refers back to one of
     *                           them is not expanded again
     * @return the property, or {@code null} for a type that is not supported
     */
    private static ModifiableValueProperty<?, ?> createSchemaProperty(
        String name, Map<?, ?> schema, Map<String, ?> specification, Set<String> resolvedReferences) {

        Set<String> references = new HashSet<>(resolvedReferences);

        Map<?, ?> resolvedSchema = resolveSchema(schema, specification, references);

        String type = (String) resolvedSchema.get("type");

        if (type == null) {
            type = resolvedSchema.containsKey("properties") || resolvedSchema.containsKey("$ref")
                ? "object" : "string";
        }

        ModifiableValueProperty<?, ?> property = switch (type) {
            case "boolean" -> name == null ? bool() : bool(name);
            case "string" -> name == null ? string() : string(name);
            case "number" -> name == null ? number() : number(name);
            case "integer" -> name == null ? integer() : integer(name);
            case "object" -> createObjectProperty(name, resolvedSchema, specification, references);
            case "array" -> createArrayProperty(name, resolvedSchema, specification, references);
            default -> null;
        };

        if (property != null && name != null) {
            property.label(name);
        }

        return property;
    }

    private static ModifiableArrayProperty createArrayProperty(
        String name, Map<?, ?> schema, Map<String, ?> specification, Set<String> resolvedReferences) {

        ModifiableArrayProperty arrayProperty = name == null ? array() : array(name);

        ModifiableValueProperty<?, ?> itemProperty = null;

        if (schema.get("items") instanceof Map<?, ?> itemsSchema) {
            itemProperty = createSchemaProperty(null, itemsSchema, specification, resolvedReferences);
        }

        return arrayProperty.items(itemProperty == null ? string() : itemProperty);
    }

    private static ModifiableObjectProperty createObjectProperty(
        String name, Map<?, ?> schema, Map<String, ?> specification, Set<String> resolvedReferences) {

        ModifiableObjectProperty objectProperty = name == null ? object() : object(name);

        if (!(schema.get("properties") instanceof Map<?, ?> schemaProperties)) {
            return objectProperty;
        }

        List<?> requiredNames = schema.get("required") instanceof List<?> list ? list : List.of();
        List<ModifiableValueProperty<?, ?>> nestedProperties = new ArrayList<>();

        for (Map.Entry<?, ?> entry : schemaProperties.entrySet()) {
            String nestedName = String.valueOf(entry.getKey());

            if (!(entry.getValue() instanceof Map<?, ?> nestedSchema) || isReadOnly(nestedSchema)) {
                continue;
            }

            ModifiableValueProperty<?, ?> nestedProperty = createSchemaProperty(
                nestedName, nestedSchema, specification, resolvedReferences);

            if (nestedProperty != null) {
                nestedProperties.add(nestedProperty.required(requiredNames.contains(nestedName)));
            }
        }

        return objectProperty.properties(nestedProperties);
    }

    private static boolean isReadOnly(Map<?, ?> schema) {
        return Boolean.TRUE.equals(schema.get("readOnly"));
    }

    /**
     * Follows a <code>$ref</code> to the schema it names. A reference that is missing from the specification, or that
     * was already resolved on the way to this schema (a schema that contains itself), is returned as it is, so the
     * caller treats it as an object without known properties instead of expanding it forever.
     */
    private static Map<?, ?> resolveSchema(
        Map<?, ?> schema, Map<String, ?> specification, Set<String> resolvedReferences) {

        Map<?, ?> resolvedSchema = schema;

        while (resolvedSchema.get("$ref") instanceof String reference) {
            String schemaName = reference.replace("#/components/schemas/", "");

            if (!resolvedReferences.add(schemaName) ||
                !(specification.get("components") instanceof Map<?, ?> components) ||
                !(components.get("schemas") instanceof Map<?, ?> schemas) ||
                !(schemas.get(schemaName) instanceof Map<?, ?> referencedSchema)) {

                break;
            }

            resolvedSchema = referencedSchema;
        }

        return resolvedSchema;
    }

    private static ModifiableValueProperty<?, ?> createHiddenProperty(
        List<String> bodyParameters,
        List<String> headerParameters,
        List<String> pathParameters,
        List<String> queryParameters) {

        Map<String, Object> hiddenMap = Map.of(
            BODY, bodyParameters,
            HEADER, headerParameters,
            PATH, pathParameters,
            QUERY, queryParameters);

        return object(HIDDEN_PROPERTIES)
            .hidden(true)
            .defaultValue(hiddenMap);
    }

    private static PropertiesContainer getPropertiesContainer(String url, String endpoint, ActionContext context) {
        Map<String, ?> body = context.http(http -> http.get(url))
            .configuration(responseType(ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        String[] endpointParts = endpoint.split(" ");

        String method = endpointParts[0].toLowerCase();
        String endpointUrl = endpointParts[1];

        List<Map<String, Object>> parameters = new ArrayList<>();

        String version = "";

        if (body.get("info") instanceof Map<?, ?> info) {
            version = String.valueOf(info.get("version"));
        }

        if (body.get("paths") instanceof Map<?, ?> paths) {
            for (Map.Entry<?, ?> pathEntry : paths.entrySet()) {
                String pathKey = String.valueOf(pathEntry.getKey());

                String replaceFirst = pathKey.replaceFirst("/" + version, "");

                if (replaceFirst.equals(endpointUrl)) {
                    Object path = pathEntry.getValue();

                    if (path instanceof Map<?, ?> pathObj) {
                        Object methodObj = pathObj.get(method);

                        if (methodObj instanceof Map<?, ?> methods) {
                            if (methods.get("parameters") instanceof List<?> parametersList) {
                                for (Object parametersObj : parametersList) {
                                    if (parametersObj instanceof Map<?, ?> parametersMap) {
                                        Map<String, Object> parametersTypedMap = new HashMap<>();

                                        parametersMap.forEach(
                                            (key, value) -> parametersTypedMap.put(String.valueOf(key), value));

                                        parameters.add(parametersTypedMap);
                                    }
                                }
                            }

                            if (methods.get("requestBody") instanceof Map<?, ?> requestBody &&
                                requestBody.get("content") instanceof Map<?, ?> content) {

                                Object jsonContent = content.get("application/json");

                                if (jsonContent instanceof Map<?, ?> jsonContentMap &&
                                    jsonContentMap.get("schema") instanceof Map<?, ?> schema) {

                                    parameters.addAll(extractPropertiesFromSchema(schema, body));
                                }
                            }
                        }
                    }
                }
            }
        }

        List<String> bodyParameters = new ArrayList<>();
        List<String> headerParameters = new ArrayList<>();
        List<String> pathParameters = new ArrayList<>();
        List<String> queryParameters = new ArrayList<>();

        List<Property.ValueProperty<?>> properties = new ArrayList<>(parameters.stream()
            .map(parameterMap -> createProperty(
                parameterMap, body, bodyParameters, headerParameters, pathParameters, queryParameters))
            .filter(Objects::nonNull)
            .toList());

        properties.add(createHiddenProperty(bodyParameters, headerParameters, pathParameters, queryParameters));

        return new PropertiesContainer(properties, bodyParameters, headerParameters, pathParameters, queryParameters);
    }
}
