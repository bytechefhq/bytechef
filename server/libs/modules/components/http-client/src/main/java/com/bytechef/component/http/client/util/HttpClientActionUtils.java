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

package com.bytechef.component.http.client.util;

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.date;
import static com.bytechef.component.definition.ComponentDsl.dateTime;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.nullable;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.time;
import static com.bytechef.component.definition.Context.Http.ResponseType;
import static com.bytechef.component.http.client.constant.HttpClientConstants.ALLOW_UNAUTHORIZED_CERTS;
import static com.bytechef.component.http.client.constant.HttpClientConstants.BODY;
import static com.bytechef.component.http.client.constant.HttpClientConstants.BODY_CONTENT;
import static com.bytechef.component.http.client.constant.HttpClientConstants.BODY_CONTENT_MIME_TYPE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.BODY_CONTENT_TYPE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.FOLLOW_ALL_REDIRECTS;
import static com.bytechef.component.http.client.constant.HttpClientConstants.FOLLOW_REDIRECT;
import static com.bytechef.component.http.client.constant.HttpClientConstants.FULL_RESPONSE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.HEADERS;
import static com.bytechef.component.http.client.constant.HttpClientConstants.IDEMPOTENCY_KEY_HEADER;
import static com.bytechef.component.http.client.constant.HttpClientConstants.IGNORE_RESPONSE_CODE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.PROXY;
import static com.bytechef.component.http.client.constant.HttpClientConstants.QUERY_PARAMETERS;
import static com.bytechef.component.http.client.constant.HttpClientConstants.RESPONSE_CONTENT_TYPE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.RESPONSE_FILENAME;
import static com.bytechef.component.http.client.constant.HttpClientConstants.RESPONSE_FORMAT;
import static com.bytechef.component.http.client.constant.HttpClientConstants.SEND_IDEMPOTENCY_KEY;
import static com.bytechef.component.http.client.constant.HttpClientConstants.TIMEOUT;
import static com.bytechef.component.http.client.constant.HttpClientConstants.URI;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.BodyContentType;
import com.bytechef.component.definition.Context.Http.RequestMethod;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 * @author Igor Beslic
 * @author Marko Kriskovic
 */
public class HttpClientActionUtils {

    private static final String DEFAULT_IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    public static List<? extends Property> idempotencyOptions() {
        return List.of(
            bool(SEND_IDEMPOTENCY_KEY)
                .label("Send Idempotency Key")
                .description(
                    "Sends a key that stays the same when this step is retried and, in most cases, when the run is restarted, so that an API that supports idempotency keys does not process the request twice. Calls from an AI agent or a script get a new key each time.")
                .defaultValue(false)
                .advancedOption(true),
            string(IDEMPOTENCY_KEY_HEADER)
                .label("Idempotency Key Header")
                .description("The name of the header that carries the key. If empty, Idempotency-Key is used.")
                .defaultValue(DEFAULT_IDEMPOTENCY_KEY_HEADER)
                .displayCondition("%s == true".formatted(SEND_IDEMPOTENCY_KEY))
                .advancedOption(true));
    }

    public static List<? extends Property> options(boolean includeBodyContentProperties) {
        List<Property> properties = new ArrayList<>();

        if (includeBodyContentProperties) {
            properties.add(
                object(BODY)
                    .label("Body")
                    .description("The body of the request.")
                    .properties(
                        string(BODY_CONTENT_TYPE)
                            .label("Body Content Type")
                            .description("Content-Type to use when sending body parameters.")
                            .options(
                                option("None", ""),
                                option("JSON", BodyContentType.JSON.name()),
                                option("XML", BodyContentType.XML.name()),
                                option("Form-Data", BodyContentType.FORM_DATA.name()),
                                option("Form-Urlencoded", BodyContentType.FORM_URL_ENCODED.name()),
                                option("Raw", BodyContentType.RAW.name()),
                                option("Binary", BodyContentType.BINARY.name())),
                        object(BODY_CONTENT)
                            .label("Body Content - JSON")
                            .description("Body Parameters to send.")
                            .displayCondition(
                                "%s.%s == '%s'".formatted(BODY, BODY_CONTENT_TYPE, BodyContentType.JSON.name()))
                            .additionalProperties(
                                array(), bool(), date(), dateTime(), integer(), nullable(), number(), object(),
                                string(), time())
                            .placeholder("Add Parameter"),
                        object(BODY_CONTENT)
                            .label("Body Content - XML")
                            .description("XML content to send.")
                            .displayCondition(
                                "%s.%s == '%s'".formatted(BODY, BODY_CONTENT_TYPE, BodyContentType.XML.name()))
                            .placeholder("Add Parameter"),
                        object(BODY_CONTENT)
                            .label("Body Content - Form Data")
                            .description("Body parameters to send.")
                            .displayCondition(
                                "%s.%s == '%s'".formatted(BODY, BODY_CONTENT_TYPE, BodyContentType.FORM_DATA.name()))
                            .placeholder("Add Parameter")
                            .additionalProperties(string(), fileEntry()),
                        object(BODY_CONTENT)
                            .label("Body Content - Form URL-Encoded")
                            .description("Body parameters to send.")
                            .displayCondition(
                                "%s.%s == '%s'".formatted(
                                    BODY, BODY_CONTENT_TYPE, BodyContentType.FORM_URL_ENCODED.name()))
                            .placeholder("Add Parameter")
                            .additionalProperties(string()),
                        string(BODY_CONTENT)
                            .label("Body Content - Raw")
                            .description("The raw text to send.")
                            .displayCondition(
                                "%s.%s == '%s'".formatted(BODY, BODY_CONTENT_TYPE, BodyContentType.RAW.name())),
                        fileEntry(BODY_CONTENT)
                            .label("Body Content - Binary")
                            .description("The object property which contains a reference to the file to upload.")
                            .displayCondition(
                                "%s.%s == '%s'".formatted(BODY, BODY_CONTENT_TYPE, BodyContentType.BINARY.name())),
                        string(BODY_CONTENT_MIME_TYPE)
                            .label("Content Type")
                            .description("Mime-Type to use when sending binary body content.")
                            .displayCondition(
                                "'%s' == %s.%s".formatted(Http.BodyContentType.BINARY.name(), BODY, BODY_CONTENT_TYPE))
                            .placeholder("text/plain"),
                        string(BODY_CONTENT_MIME_TYPE)
                            .label("Content Type")
                            .description("Mime-Type to use when sending raw body content.")
                            .displayCondition(
                                "'%s' == %s.%s".formatted(Http.BodyContentType.RAW.name(), BODY, BODY_CONTENT_TYPE))
                            .defaultValue("text/plain")
                            .placeholder("text/plain")));
        }

        properties.addAll(
            List.of(
                bool(FULL_RESPONSE)
                    .label("Full Response")
                    .description("Returns the full response data instead of only the body.")
                    .defaultValue(false)
                    .advancedOption(true),
                bool(FOLLOW_ALL_REDIRECTS)
                    .label("Follow All Redirects")
                    .description("Follow non-GET HTTP 3xx redirects.")
                    .defaultValue(false)
                    .advancedOption(true),
                bool(FOLLOW_REDIRECT)
                    .label("Follow GET Redirect")
                    .description("Follow GET HTTP 3xx redirects.")
                    .defaultValue(false)
                    .advancedOption(true),
                bool(IGNORE_RESPONSE_CODE)
                    .label("Ignore Response Code")
                    .description("Succeeds also when the status code is not 2xx.")
                    .defaultValue(false)
                    .advancedOption(true),
                string(PROXY)
                    .label("Proxy")
                    .description("HTTP proxy to use.")
                    .placeholder("https://myproxy:3128")
                    .advancedOption(true),
                integer(TIMEOUT)
                    .label("Timeout")
                    .description(
                        "Time in ms to wait for the connection to be established before aborting the request.")
                    .defaultValue(1000)
                    .minValue(1)
                    .advancedOption(true)));

        return properties;
    }

    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    public static Object execute(Parameters inputParameters, RequestMethod requestMethod, Context context) {
        return execute(
            inputParameters, requestMethod, context,
            (Map) inputParameters.getMap(HEADERS, List.class, Collections.emptyMap()),
            (Map) inputParameters.getMap(QUERY_PARAMETERS, List.class, Collections.emptyMap()));
    }

    public static Object executeV2(Parameters inputParameters, RequestMethod requestMethod, ActionContext context) {
        Map<String, List<String>> headers = toMultiValueMap(
            inputParameters.getMap(HEADERS, Object.class, Collections.emptyMap()), context);

        if (inputParameters.getBoolean(SEND_IDEMPOTENCY_KEY, false)) {
            addIdempotencyKeyHeader(headers, inputParameters, context);
        }

        return execute(
            inputParameters, requestMethod, context, headers,
            toMultiValueMap(inputParameters.getMap(QUERY_PARAMETERS, Object.class, Collections.emptyMap()), context));
    }

    public static ActionDefinition.PerformFunction getPerform(RequestMethod requestMethod) {
        return (inputParameters, connectionParameters, context) -> execute(
            inputParameters, requestMethod, context);
    }

    public static ActionDefinition.PerformFunction getPerformV2(RequestMethod requestMethod) {
        return (inputParameters, connectionParameters, context) -> executeV2(
            inputParameters, requestMethod, context);
    }

    @SafeVarargs
    public static Property[] toArray(List<? extends Property>... propertiesArray) {
        List<? super Property> allProperties = new ArrayList<>();

        for (List<? extends Property> properties : propertiesArray) {
            allProperties.addAll(properties);
        }

        return allProperties.toArray(Property[]::new);
    }

    private static void addIdempotencyKeyHeader(
        Map<String, List<String>> headers, Parameters inputParameters, ActionContext context) {

        String headerName = inputParameters.getString(IDEMPOTENCY_KEY_HEADER);

        if (headerName == null || headerName.isBlank()) {
            headerName = DEFAULT_IDEMPOTENCY_KEY_HEADER;
        }

        headerName = headerName.strip();

        for (String name : headers.keySet()) {
            if (name.equalsIgnoreCase(headerName)) {
                throw new IllegalArgumentException(
                    "The header '%s' is already set. Remove it, or turn off Send Idempotency Key."
                        .formatted(headerName));
            }
        }

        headers.put(headerName, List.of(context.getIdempotencyKey()));
    }

    private static Object execute(
        Parameters inputParameters, RequestMethod requestMethod, Context context, Map<String, List<String>> headers,
        Map<String, List<String>> queryParameters) {

        Http.Response response =
            context
                .http(http -> http.exchange(inputParameters.getRequiredString(URI), requestMethod))
                .configuration(
                    Http.allowUnauthorizedCerts(inputParameters.getBoolean(ALLOW_UNAUTHORIZED_CERTS, false))
                        .filename(inputParameters.getString(RESPONSE_FILENAME))
                        .followAllRedirects(inputParameters.getBoolean(FOLLOW_ALL_REDIRECTS, false))
                        .followRedirect(inputParameters.getBoolean(FOLLOW_REDIRECT, false))
                        .ignoreResponseCode(inputParameters.getBoolean(IGNORE_RESPONSE_CODE, false))
                        .proxy(inputParameters.getString(PROXY))
                        .responseType(getResponseType(inputParameters))
                        .connectTimeout(Duration.ofMillis(inputParameters.getInteger(TIMEOUT, 10000))))
                .headers(headers)
                .queryParameters(queryParameters)
                .body(getBody(inputParameters, getBodyContentType(inputParameters)))
                .execute();

        int statusCode = response.getStatusCode();

        if (!inputParameters.getBoolean(IGNORE_RESPONSE_CODE, false) && (statusCode < 200 || statusCode > 299)) {
            throw ProviderException.getProviderException(statusCode, response.getBody(), response.getHeaders());
        }

        if (inputParameters.getBoolean(FULL_RESPONSE, false)) {
            return response;
        } else {
            return response.getBody();
        }
    }

    private static Map<String, List<String>> toMultiValueMap(Map<String, Object> map, Context context) {
        Map<String, List<String>> multiValueMap = new LinkedHashMap<>();

        for (Map.Entry<String, Object> entry : map.entrySet()) {
            Object value = entry.getValue();

            if (value == null) {
                continue;
            }

            List<String> values = new ArrayList<>();

            if (value instanceof Collection<?> collection) {
                for (Object item : collection) {
                    if (item != null) {
                        values.add(toStringValue(item, context));
                    }
                }
            } else {
                values.add(toStringValue(value, context));
            }

            multiValueMap.put(entry.getKey(), values);
        }

        return multiValueMap;
    }

    private static String toStringValue(Object value, Context context) {
        if (value instanceof Map<?, ?> || value instanceof Collection<?>) {
            return context.json(json -> json.write(value));
        }

        return String.valueOf(value);
    }

    private static BodyContentType getBodyContentType(Parameters inputParameters) {
        if (!inputParameters.containsKey(BODY)) {
            return null;
        }

        String bodyContentTypeParameter = inputParameters.getFromPath(BODY + "." + BODY_CONTENT_TYPE, String.class);

        return bodyContentTypeParameter == null
            ? null
            : Http.BodyContentType.valueOf(bodyContentTypeParameter.toUpperCase());
    }

    private static Body getBody(Parameters inputParameters, BodyContentType bodyContentType) {
        Body body = null;

        if (inputParameters.containsKey(BODY)) {
            String bodyContentPath = BODY + "." + BODY_CONTENT;
            String bodyContentMimeTypePath = BODY + "." + BODY_CONTENT_MIME_TYPE;

            if (bodyContentType == Http.BodyContentType.BINARY) {
                body = Http.Body.of(
                    inputParameters.getRequiredFromPath(bodyContentPath, FileEntry.class),
                    inputParameters.getFromPath(bodyContentMimeTypePath, String.class));
            } else if (bodyContentType == Http.BodyContentType.FORM_DATA) {
                body = Http.Body.of(
                    inputParameters.getMapFromPath(bodyContentPath, List.of(FileEntry.class), Map.of()),
                    bodyContentType);
            } else if (bodyContentType == Http.BodyContentType.FORM_URL_ENCODED) {
                body = Http.Body.of(
                    inputParameters.getFromPath(bodyContentPath, new TypeReference<Map<String, ?>>() {}, Map.of()),
                    bodyContentType);
            } else if (bodyContentType == Http.BodyContentType.JSON || bodyContentType == Http.BodyContentType.XML) {
                Object bodyContent = inputParameters.getFromPath(bodyContentPath, Object.class, Map.of());

                if (bodyContent instanceof List<?> list) {
                    body = Http.Body.of(list, bodyContentType);
                } else {
                    @SuppressWarnings("unchecked")
                    Map<String, ?> bodyContentMap = (Map<String, ?>) bodyContent;

                    body = Http.Body.of(bodyContentMap, bodyContentType);
                }
            } else {
                body = Http.Body.of(
                    inputParameters.getFromPath(bodyContentPath, String.class),
                    inputParameters.getFromPath(bodyContentMimeTypePath, String.class, "text/plain"));
            }
        }

        return body;
    }

    private static ResponseType getResponseType(Parameters inputParameters) {
        if (inputParameters.containsKey(RESPONSE_FORMAT)) {
            String responseFormat = inputParameters.getString(RESPONSE_FORMAT);

            if (responseFormat.equals(String.valueOf(ResponseType.BINARY.getType()))) {
                String responseContentType = inputParameters.getString(RESPONSE_CONTENT_TYPE);

                return ResponseType.binary(responseContentType);
            } else {
                return Http.ResponseType.valueOf(responseFormat);
            }
        } else {
            return ResponseType.JSON;
        }
    }
}
